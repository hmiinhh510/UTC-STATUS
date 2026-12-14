<?php
/**
 * UTH STATUS — Pure-PHP Gmail SMTP Mailer cho OTP xác thực Sinh viên.
 *
 * Sử dụng socket TLS/SSL chuẩn PHP (không cần Composer/PHPMailer) và tự động
 * fallback sang `storage/otp_mail.log` khi chưa cấu hình thông tin Gmail SMTP.
 */

declare(strict_types=1);

/**
 * Tải cấu hình SMTP theo thứ tự ưu tiên:
 * 1) Giá trị mặc định
 * 2) File `config/mail_config.local.php` (nếu tồn tại)
 * 3) Biến môi trường `UTH_SMTP_*`
 * 4) Mảng `$override` truyền trực tiếp (dùng trong test/runtime override)
 *
 * @param array<string, mixed>|null $override
 * @return array<string, mixed>
 */
function loadSmtpMailConfig(?array $override = null): array
{
    $config = [
        'host'       => 'smtp.gmail.com',
        'port'       => 587,
        'encryption' => 'tls',
        'username'   => '',
        'password'   => '',
        'from_email' => '',
        'from_name'  => 'UTH STATUS',
        'timeout'    => 15,
    ];

    $localFile = __DIR__ . '/mail_config.local.php';
    if (is_file($localFile)) {
        $loaded = require $localFile;
        if (is_array($loaded)) {
            $config = array_merge($config, $loaded);
        }
    }

    $envMap = [
        'UTH_SMTP_HOST'       => 'host',
        'UTH_SMTP_PORT'       => 'port',
        'UTH_SMTP_ENCRYPTION' => 'encryption',
        'UTH_SMTP_USER'       => 'username',
        'UTH_SMTP_PASS'       => 'password',
        'UTH_SMTP_FROM_EMAIL' => 'from_email',
        'UTH_SMTP_FROM_NAME'  => 'from_name',
        'UTH_SMTP_TIMEOUT'    => 'timeout',
    ];

    foreach ($envMap as $envKey => $cfgKey) {
        $val = getenv($envKey);
        if ($val !== false && $val !== '') {
            $config[$cfgKey] = ($cfgKey === 'port' || $cfgKey === 'timeout') ? (int) $val : $val;
        }
    }

    if (is_array($override)) {
        $config = array_merge($config, $override);
    }

    $config['host']       = trim((string) ($config['host'] ?? 'smtp.gmail.com'));
    $config['port']       = (int) ($config['port'] ?? 587);
    $config['encryption'] = strtolower(trim((string) ($config['encryption'] ?? 'tls')));
    $config['username']   = trim((string) ($config['username'] ?? ''));
    $config['password']   = str_replace(' ', '', trim((string) ($config['password'] ?? '')));
    $config['from_email'] = trim((string) ($config['from_email'] ?? ''));
    if ($config['from_email'] === '') {
        $config['from_email'] = $config['username'];
    }
    $config['from_name'] = trim((string) ($config['from_name'] ?? 'UTH STATUS')) ?: 'UTH STATUS';
    $config['timeout']   = max(5, (int) ($config['timeout'] ?? 15));

    return $config;
}

/**
 * Kiểm tra cấu hình SMTP đã có đủ host, username và App Password chưa.
 *
 * @param array<string, mixed> $config
 */
function isSmtpConfigured(array $config): bool
{
    return !empty($config['host'])
        && !empty($config['username'])
        && !empty($config['password'])
        && filter_var((string) ($config['from_email'] ?: $config['username']), FILTER_VALIDATE_EMAIL) !== false;
}

/**
 * Làm sạch chuỗi header email để chống header injection.
 */
function sanitizeMailHeaderValue(string $value): string
{
    return trim(str_replace(["\r", "\n", "\0"], '', $value));
}

/**
 * Mã hóa header UTF-8 theo RFC 2047 (Base64).
 */
function encodeMailHeaderUtf8(string $value): string
{
    $clean = sanitizeMailHeaderValue($value);
    if ($clean === '') {
        return '';
    }
    if (preg_match('/^[\x20-\x7E]+$/', $clean) === 1) {
        return $clean;
    }
    return '=?UTF-8?B?' . base64_encode($clean) . '?=';
}

/**
 * Đọc phản hồi đa dòng từ kết nối SMTP và kiểm tra mã trạng thái kỳ vọng.
 *
 * @param resource $socket
 * @param int[]    $expectedCodes
 * @return array{code:int, message:string}
 */
function smtpReadResponse($socket, array $expectedCodes): array
{
    $lines = [];
    $code = 0;

    while (!feof($socket)) {
        $line = fgets($socket, 2048);
        if ($line === false) {
            throw new RuntimeException('Không đọc được phản hồi từ máy chủ SMTP.');
        }
        $lines[] = rtrim($line, "\r\n");
        if (preg_match('/^(\d{3})([\s-])/', $line, $m) === 1) {
            $code = (int) $m[1];
            if ($m[2] === ' ') {
                break;
            }
        } else {
            break;
        }
    }

    $message = implode("\n", $lines);
    if (!in_array($code, $expectedCodes, true)) {
        throw new RuntimeException("SMTP lỗi (mã {$code}): {$message}");
    }

    return ['code' => $code, 'message' => $message];
}

/**
 * Gửi một lệnh SMTP và đọc phản hồi.
 *
 * @param resource $socket
 * @param int[]    $expectedCodes
 * @return array{code:int, message:string}
 */
function smtpSendCommand($socket, string $command, array $expectedCodes): array
{
    $written = fwrite($socket, $command . "\r\n");
    if ($written === false) {
        throw new RuntimeException('Không thể gửi dữ liệu tới máy chủ SMTP.');
    }
    return smtpReadResponse($socket, $expectedCodes);
}

/**
 * Gửi email qua giao thức SMTP (hỗ trợ Gmail STARTTLS cổng 587 hoặc SSL cổng 465).
 *
 * @param array<string, mixed>|null $configOverride
 * @return array{ok:bool, error:?string}
 */
function sendEmailViaSmtp(
    string $toEmail,
    string $toName,
    string $subject,
    string $htmlBody,
    string $textBody = '',
    ?array $configOverride = null
): array {
    $config    = loadSmtpMailConfig($configOverride);
    $toEmail   = sanitizeMailHeaderValue($toEmail);
    $toName    = sanitizeMailHeaderValue($toName);
    $subject   = sanitizeMailHeaderValue($subject);
    $fromEmail = sanitizeMailHeaderValue((string) $config['from_email']);
    $fromName  = sanitizeMailHeaderValue((string) $config['from_name']);

    if (!filter_var($toEmail, FILTER_VALIDATE_EMAIL)) {
        return ['ok' => false, 'error' => 'Địa chỉ email người nhận không hợp lệ.'];
    }
    if (!isSmtpConfigured($config)) {
        return ['ok' => false, 'error' => 'Chưa cấu hình tài khoản/mật khẩu ứng dụng SMTP Gmail.'];
    }

    $transport = ($config['encryption'] === 'ssl') ? 'ssl' : 'tcp';
    $remote    = "{$transport}://{$config['host']}:{$config['port']}";
    $context   = stream_context_create([
        'ssl' => [
            'verify_peer'       => true,
            'verify_peer_name'  => true,
            'allow_self_signed' => false,
        ],
    ]);

    $errno  = 0;
    $errstr = '';
    $socket = @stream_socket_client($remote, $errno, $errstr, (int) $config['timeout'], STREAM_CLIENT_CONNECT, $context);
    if (!is_resource($socket)) {
        return ['ok' => false, 'error' => "Không thể kết nối SMTP ({$errno}): {$errstr}"];
    }

    stream_set_timeout($socket, (int) $config['timeout']);

    try {
        smtpReadResponse($socket, [220]);

        $ehloHost = preg_replace('/[^a-zA-Z0-9.-]/', '', (string) ($_SERVER['HTTP_HOST'] ?? 'localhost')) ?: 'localhost';
        smtpSendCommand($socket, "EHLO {$ehloHost}", [250]);

        if ($config['encryption'] === 'tls') {
            smtpSendCommand($socket, 'STARTTLS', [220]);
            $cryptoOk = @stream_socket_enable_crypto($socket, true, STREAM_CRYPTO_METHOD_TLSv1_2_CLIENT | STREAM_CRYPTO_METHOD_TLSv1_3_CLIENT);
            if ($cryptoOk !== true) {
                throw new RuntimeException('Không thể bật mã hóa STARTTLS với máy chủ SMTP.');
            }
            smtpSendCommand($socket, "EHLO {$ehloHost}", [250]);
        }

        smtpSendCommand($socket, 'AUTH LOGIN', [334]);
        smtpSendCommand($socket, base64_encode((string) $config['username']), [334]);
        smtpSendCommand($socket, base64_encode((string) $config['password']), [235]);

        smtpSendCommand($socket, "MAIL FROM:<{$fromEmail}>", [250]);
        smtpSendCommand($socket, "RCPT TO:<{$toEmail}>", [250, 251]);
        smtpSendCommand($socket, 'DATA', [354]);

        if ($textBody === '') {
            $textBody = trim(strip_tags(str_replace(['<br>', '<br/>', '<br />', '</p>', '</div>'], "\n", $htmlBody)));
        }

        $boundary = '=_uth_otp_' . bin2hex(random_bytes(12));
        $fromHeader = $fromName !== ''
            ? encodeMailHeaderUtf8($fromName) . " <{$fromEmail}>"
            : "<{$fromEmail}>";
        $toHeader = $toName !== ''
            ? encodeMailHeaderUtf8($toName) . " <{$toEmail}>"
            : "<{$toEmail}>";
        $messageId = sprintf('<%s.%d@uth-status.local>', bin2hex(random_bytes(8)), time());

        $headers = [
            'Date: ' . date('r'),
            'From: ' . $fromHeader,
            'To: ' . $toHeader,
            'Subject: ' . encodeMailHeaderUtf8($subject),
            'Message-ID: ' . $messageId,
            'MIME-Version: 1.0',
            'Content-Type: multipart/alternative; boundary="' . $boundary . '"',
        ];

        $bodyParts = [
            "--{$boundary}",
            'Content-Type: text/plain; charset=UTF-8',
            'Content-Transfer-Encoding: base64',
            '',
            rtrim(chunk_split(base64_encode($textBody), 76, "\r\n")),
            "--{$boundary}",
            'Content-Type: text/html; charset=UTF-8',
            'Content-Transfer-Encoding: base64',
            '',
            rtrim(chunk_split(base64_encode($htmlBody), 76, "\r\n")),
            "--{$boundary}--",
        ];

        $rawMessage = implode("\r\n", $headers) . "\r\n\r\n" . implode("\r\n", $bodyParts);
        // Dot-stuffing theo RFC 5321
        $rawMessage = preg_replace('/(?m)^\./', '..', $rawMessage);

        $written = fwrite($socket, $rawMessage . "\r\n.\r\n");
        if ($written === false) {
            throw new RuntimeException('Không thể gửi nội dung email qua SMTP.');
        }

        smtpReadResponse($socket, [250]);
        @smtpSendCommand($socket, 'QUIT', [221]);
        @fclose($socket);

        return ['ok' => true, 'error' => null];
    } catch (Throwable $e) {
        @fclose($socket);
        return ['ok' => false, 'error' => $e->getMessage()];
    }
}

/**
 * Kiểm tra phản hồi trả về từ HTTPS mail relay để phát hiện trang HTML đăng nhập hoặc JSON báo lỗi.
 *
 * @return array{ok:bool, error:?string}
 */
function parseHttpRelayResponseBody(string $body): array {
    $trimmed = trim($body);
    if ($trimmed !== '' && (stripos($trimmed, '<html') !== false || stripos($trimmed, 'accounts.google.com') !== false)) {
        return ['ok' => false, 'error' => 'HTTPS mail relay trả về trang HTML/đăng nhập thay vì JSON (kiểm tra quyền truy cập Anyone của Web App).'];
    }

    $decoded = json_decode($trimmed, true);
    if (is_array($decoded) && array_key_exists('ok', $decoded) && $decoded['ok'] !== true) {
        return ['ok' => false, 'error' => (string) ($decoded['error'] ?? 'HTTPS mail relay báo lỗi khi gửi email.')];
    }

    return ['ok' => true, 'error' => null];
}

/**
 * Gửi email qua HTTPS webhook relay (dự phòng khi hosting cloud chặn cổng SMTP 587/465).
 *
 * @return array{ok:bool, error:?string}
 */
function sendEmailViaHttpRelay(
    string $toEmail,
    string $toName,
    string $subject,
    string $htmlBody,
    string $textBody,
    string $webhookUrl,
    string $secret = ''
): array {
    $toEmail    = sanitizeMailHeaderValue($toEmail);
    $toName     = sanitizeMailHeaderValue($toName);
    $subject    = sanitizeMailHeaderValue($subject);
    $webhookUrl = trim($webhookUrl);

    if (!filter_var($toEmail, FILTER_VALIDATE_EMAIL)) {
        return ['ok' => false, 'error' => 'Địa chỉ email người nhận không hợp lệ.'];
    }
    if (!filter_var($webhookUrl, FILTER_VALIDATE_URL) || stripos($webhookUrl, 'https://') !== 0) {
        return ['ok' => false, 'error' => 'URL webhook relay phải dùng giao thức HTTPS hợp lệ.'];
    }

    $payload = json_encode([
        'to_email' => $toEmail,
        'to_name'  => $toName,
        'subject'  => $subject,
        'html'     => $htmlBody,
        'text'     => $textBody,
        'secret'   => $secret,
    ], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);

    if ($payload === false) {
        return ['ok' => false, 'error' => 'Không thể mã hóa dữ liệu email JSON.'];
    }

    if (function_exists('curl_init')) {
        $ch = curl_init($webhookUrl);
        curl_setopt_array($ch, [
            CURLOPT_POST           => true,
            CURLOPT_POSTFIELDS     => $payload,
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_FOLLOWLOCATION => true,
            CURLOPT_MAXREDIRS      => 5,
            CURLOPT_CONNECTTIMEOUT => 10,
            CURLOPT_TIMEOUT        => 15,
            CURLOPT_HTTPHEADER     => ['Content-Type: application/json; charset=UTF-8'],
        ]);
        $respBody = curl_exec($ch);
        $httpCode = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $curlErr  = curl_error($ch);
        curl_close($ch);

        if ($respBody === false || $httpCode < 200 || $httpCode >= 300) {
            return ['ok' => false, 'error' => $curlErr !== '' ? $curlErr : "HTTP relay lỗi mã {$httpCode}"];
        }
        return parseHttpRelayResponseBody((string) $respBody);
    }

    $ctx = stream_context_create([
        'http' => [
            'method'  => 'POST',
            'header'  => "Content-Type: application/json; charset=UTF-8\r\n",
            'content' => $payload,
            'timeout' => 15,
        ],
    ]);
    $raw = @file_get_contents($webhookUrl, false, $ctx);
    if ($raw === false) {
        return ['ok' => false, 'error' => 'Không thể gửi yêu cầu tới HTTPS mail relay.'];
    }
    return parseHttpRelayResponseBody((string) $raw);
}

/**
 * Tạo nội dung email OTP và gửi cho sinh viên (SMTP Gmail nếu đã cấu hình,
 * hoặc fallback sang `storage/otp_mail.log` khi chưa thiết lập App Password).
 *
 * @param array<string, mixed> $options Hỗ trợ: 'dry_run' => bool, 'log_path' => string, 'smtp_config' => array
 * @return array{ok:bool, transport:string, subject:string, html:string, text:string, error:?string}
 */
function sendStudentOtpEmail(
    string $toEmail,
    string $toName,
    string $otpCode,
    string $purpose,
    int $ttlMinutes = 5,
    array $options = []
): array {
    $purposeMeta = [
        'student_register' => [
            'action_label' => 'Đăng ký tài khoản Sinh viên',
            'subject'      => '[UTH STATUS] Mã OTP xác thực đăng ký tài khoản',
        ],
        'password_reset'   => [
            'action_label' => 'Đặt lại mật khẩu tài khoản',
            'subject'      => '[UTH STATUS] Mã OTP đặt lại mật khẩu',
        ],
        'student_login'    => [
            'action_label' => 'Đăng nhập tài khoản Sinh viên',
            'subject'      => '[UTH STATUS] Mã OTP xác thực đăng nhập',
        ],
    ];
    $meta        = $purposeMeta[$purpose] ?? $purposeMeta['student_login'];
    $actionLabel = $meta['action_label'];
    $subject     = $meta['subject'];

    $safeName = htmlspecialchars($toName !== '' ? $toName : 'Sinh viên UTH', ENT_QUOTES, 'UTF-8');
    $safeOtp  = htmlspecialchars($otpCode, ENT_QUOTES, 'UTF-8');
    $safeAct  = htmlspecialchars($actionLabel, ENT_QUOTES, 'UTF-8');

    $htmlBody = <<<HTML
<!DOCTYPE html>
<html lang="vi">
<head><meta charset="UTF-8" /></head>
<body style="margin:0;padding:24px;background:#f4f7f9;font-family:Arial,Helvetica,sans-serif;color:#111827;">
  <div style="max-width:520px;margin:0 auto;background:#ffffff;border:1px solid #e5e7eb;border-radius:12px;overflow:hidden;">
    <div style="background:#00696b;color:#ffffff;padding:18px 24px;">
      <div style="font-size:18px;font-weight:700;">UTH STATUS</div>
      <div style="font-size:13px;opacity:0.9;">Hệ thống Lịch &amp; Trạng thái Dịch vụ CNTT — ĐH GTVT TP.HCM</div>
    </div>
    <div style="padding:24px;">
      <p style="margin:0 0 12px 0;font-size:14px;">Xin chào <strong>{$safeName}</strong>,</p>
      <p style="margin:0 0 16px 0;font-size:14px;line-height:1.5;">
        Bạn vừa yêu cầu <strong>{$safeAct}</strong> trên cổng UTH STATUS. Vui lòng nhập mã xác thực OTP gồm 6 chữ số bên dưới để tiếp tục:
      </p>
      <div style="margin:20px 0;padding:16px;background:#f0fdfa;border:1px dashed #008285;border-radius:10px;text-align:center;">
        <span style="font-size:30px;font-weight:700;letter-spacing:8px;color:#00696b;font-family:'Courier New',monospace;">{$safeOtp}</span>
      </div>
      <p style="margin:0 0 10px 0;font-size:13px;color:#4b5563;">
        • Mã OTP có hiệu lực trong <strong>{$ttlMinutes} phút</strong> và chỉ sử dụng được một lần.<br />
        • Tuyệt đối không chia sẻ mã này cho bất kỳ ai. Nếu không phải bạn thực hiện, vui lòng bỏ qua email này.
      </p>
    </div>
    <div style="padding:12px 24px;background:#f9fafb;border-top:1px solid #e5e7eb;font-size:12px;color:#6b7280;">
      Email được gửi tự động từ hệ thống UTH STATUS.
    </div>
  </div>
</body>
</html>
HTML;

    $displayName = $toName !== '' ? $toName : 'Sinh viên UTH';
    $textBody = implode("\n", [
        "Xin chào {$displayName},",
        '',
        "Bạn vừa yêu cầu {$actionLabel} trên UTH STATUS.",
        "Mã OTP xác thực của bạn là: {$otpCode}",
        "Mã có hiệu lực trong {$ttlMinutes} phút và chỉ dùng một lần.",
        'Không chia sẻ mã này cho người khác.',
    ]);

    if (!empty($options['dry_run'])) {
        return [
            'ok'        => true,
            'transport' => 'dry_run',
            'subject'   => $subject,
            'html'      => $htmlBody,
            'text'      => $textBody,
            'error'     => null,
        ];
    }

    $disableSmtp = (getenv('UTH_MAIL_DISABLE_SMTP') === '1');
    $webhookUrl  = trim((string) (getenv('UTH_MAIL_WEBHOOK_URL') ?: ''));
    if (!$disableSmtp && $webhookUrl !== '') {
        $relayResult = sendEmailViaHttpRelay(
            $toEmail,
            $displayName,
            $subject,
            $htmlBody,
            $textBody,
            $webhookUrl,
            (string) (getenv('UTH_MAIL_WEBHOOK_SECRET') ?: '')
        );
        return [
            'ok'        => $relayResult['ok'],
            'transport' => 'http_relay',
            'subject'   => $subject,
            'html'      => $htmlBody,
            'text'      => $textBody,
            'error'     => $relayResult['error'],
        ];
    }

    $smtpConfig  = loadSmtpMailConfig(is_array($options['smtp_config'] ?? null) ? $options['smtp_config'] : null);
    if (!$disableSmtp && isSmtpConfigured($smtpConfig)) {
        $smtpResult = sendEmailViaSmtp($toEmail, $displayName, $subject, $htmlBody, $textBody, $smtpConfig);
        return [
            'ok'        => $smtpResult['ok'],
            'transport' => 'smtp',
            'subject'   => $subject,
            'html'      => $htmlBody,
            'text'      => $textBody,
            'error'     => $smtpResult['error'],
        ];
    }

    // Fallback phát triển cục bộ khi chưa điền Gmail App Password
    $logPath = (string) ($options['log_path'] ?? (__DIR__ . '/../storage/otp_mail.log'));
    $logDir  = dirname($logPath);
    if (!is_dir($logDir)) {
        @mkdir($logDir, 0775, true);
    }

    $logEntry = sprintf(
        "[%s] TO=%s | PURPOSE=%s | SUBJECT=%s | OTP=%s\n",
        date('Y-m-d H:i:s'),
        $toEmail,
        $purpose,
        $subject,
        $otpCode
    );
    $written = @file_put_contents($logPath, $logEntry, FILE_APPEND | LOCK_EX);

    return [
        'ok'        => $written !== false,
        'transport' => 'log',
        'subject'   => $subject,
        'html'      => $htmlBody,
        'text'      => $textBody,
        'error'     => $written === false ? 'Không thể ghi file log OTP cục bộ.' : null,
    ];
}
