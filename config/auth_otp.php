<?php
/**
 * UTH STATUS — Dịch vụ tạo, xác thực và giới hạn tần suất OTP qua Email.
 *
 * Dùng chung cho luồng:
 *   - `student_login`: Xác thực bước 2 sau khi Sinh viên nhập đúng mật khẩu.
 *   - `student_register`: Xác thực email trước khi tạo mới tài khoản Sinh viên.
 *   - `password_reset`: Xác thực email để đặt lại mật khẩu khi quên mật khẩu.
 */

declare(strict_types=1);

const AUTH_OTP_TTL_SECONDS             = 300; // 5 phút
const AUTH_OTP_MAX_ATTEMPTS            = 5;   // Tối đa 5 lần nhập sai
const AUTH_OTP_RESEND_COOLDOWN_SECONDS = 60;  // Chờ 60 giây trước khi gửi lại

const AUTH_OTP_VALID_PURPOSES = ['student_login', 'student_register', 'password_reset'];

/**
 * Sinh mã OTP ngẫu nhiên gồm 6 chữ số (000000 - 999999).
 */
function generateSixDigitOtp(): string
{
    return str_pad((string) random_int(0, 999999), 6, '0', STR_PAD_LEFT);
}

/**
 * Băm mã OTP theo mục đích và email bằng SHA-256 (không lưu plaintext trong DB).
 */
function hashAuthOtp(string $otpCode, string $purpose, string $email): string
{
    $normalized = strtolower(trim($purpose)) . '|' . strtolower(trim($email)) . '|' . trim($otpCode);
    return hash('sha256', $normalized);
}

/**
 * Che bớt địa chỉ email khi hiển thị trên màn hình nhập OTP (vd: sv***@gmail.com).
 */
function maskEmailAddress(string $email): string
{
    $email = trim($email);
    $atPos = strpos($email, '@');
    if ($atPos === false) {
        return $email;
    }

    $local  = substr($email, 0, $atPos);
    $domain = substr($email, $atPos);
    $len    = strlen($local);

    if ($len <= 1) {
        $maskedLocal = '*';
    } elseif ($len <= 3) {
        $maskedLocal = substr($local, 0, 1) . str_repeat('*', $len - 1);
    } else {
        $maskedLocal = substr($local, 0, 2) . str_repeat('*', min(5, $len - 2)) . substr($local, -1);
    }

    return $maskedLocal . $domain;
}

/**
 * Kiểm tra thời gian chờ còn lại (giây) trước khi được gửi lại OTP.
 */
function getOtpResendCooldownRemaining(
    PDO $pdo,
    string $purpose,
    string $email,
    int $cooldownSeconds = AUTH_OTP_RESEND_COOLDOWN_SECONDS
): int {
    $email = strtolower(trim($email));
    if (!in_array($purpose, AUTH_OTP_VALID_PURPOSES, true) || $email === '' || $cooldownSeconds <= 0) {
        return 0;
    }

    $stmt = $pdo->prepare(
        'SELECT TIMESTAMPDIFF(SECOND, created_at, NOW()) AS elapsed_sec
         FROM auth_otps
         WHERE purpose = :purpose AND email = :email
         ORDER BY id DESC
         LIMIT 1'
    );
    $stmt->execute([
        ':purpose' => $purpose,
        ':email'   => $email,
    ]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$row) {
        return 0;
    }

    $elapsed = (int) ($row['elapsed_sec'] ?? 0);
    if ($elapsed < 0) {
        $elapsed = 0;
    }

    return max(0, $cooldownSeconds - $elapsed);
}

/**
 * Tạo thử thách OTP mới và vô hiệu hóa các OTP chưa dùng trước đó cùng (purpose, email).
 *
 * @param array<string, mixed> $payload
 * @return array{id:int, otp:string, email:string, purpose:string, expires_at:string}
 */
function createAuthOtpChallenge(
    PDO $pdo,
    string $purpose,
    string $email,
    ?int $userId = null,
    array $payload = [],
    string $ipAddress = '',
    int $ttlSeconds = AUTH_OTP_TTL_SECONDS
): array {
    if (!in_array($purpose, AUTH_OTP_VALID_PURPOSES, true)) {
        throw new InvalidArgumentException("Mục đích OTP không hợp lệ: {$purpose}");
    }

    $normalizedEmail = strtolower(trim($email));
    $ttlSeconds      = max(30, $ttlSeconds);

    // Vô hiệu hóa các OTP cũ chưa tiêu thụ để tránh dùng lại mã cũ
    $invalidateStmt = $pdo->prepare(
        'UPDATE auth_otps
         SET consumed_at = NOW()
         WHERE purpose = :purpose AND email = :email AND consumed_at IS NULL'
    );
    $invalidateStmt->execute([
        ':purpose' => $purpose,
        ':email'   => $normalizedEmail,
    ]);

    $otpCode = generateSixDigitOtp();
    $otpHash = hashAuthOtp($otpCode, $purpose, $normalizedEmail);
    $payloadJson = !empty($payload)
        ? json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES)
        : null;

    $insertStmt = $pdo->prepare(
        'INSERT INTO auth_otps (purpose, user_id, email, otp_hash, payload_json, attempts, expires_at, ip_address, created_at)
         VALUES (:purpose, :uid, :email, :otp_hash, :payload_json, 0, DATE_ADD(NOW(), INTERVAL :ttl SECOND), :ip, NOW())'
    );
    $insertStmt->bindValue(':purpose', $purpose, PDO::PARAM_STR);
    if ($userId !== null && $userId > 0) {
        $insertStmt->bindValue(':uid', $userId, PDO::PARAM_INT);
    } else {
        $insertStmt->bindValue(':uid', null, PDO::PARAM_NULL);
    }
    $insertStmt->bindValue(':email', $normalizedEmail, PDO::PARAM_STR);
    $insertStmt->bindValue(':otp_hash', $otpHash, PDO::PARAM_STR);
    if ($payloadJson !== null) {
        $insertStmt->bindValue(':payload_json', $payloadJson, PDO::PARAM_STR);
    } else {
        $insertStmt->bindValue(':payload_json', null, PDO::PARAM_NULL);
    }
    $insertStmt->bindValue(':ttl', $ttlSeconds, PDO::PARAM_INT);
    $insertStmt->bindValue(':ip', substr(trim($ipAddress), 0, 45), PDO::PARAM_STR);
    $insertStmt->execute();

    $challengeId = (int) $pdo->lastInsertId();
    $expStmt = $pdo->prepare('SELECT expires_at FROM auth_otps WHERE id = :id LIMIT 1');
    $expStmt->execute([':id' => $challengeId]);
    $expiresAt = (string) ($expStmt->fetchColumn() ?: date('Y-m-d H:i:s', time() + $ttlSeconds));

    return [
        'id'         => $challengeId,
        'otp'        => $otpCode,
        'email'      => $normalizedEmail,
        'purpose'    => $purpose,
        'expires_at' => $expiresAt,
    ];
}

/**
 * Xác thực mã OTP người dùng nhập. Đảm bảo dùng 1 lần và khóa sau N lần sai.
 *
 * @return array{
 *     ok:bool,
 *     error:?string,
 *     locked:bool,
 *     remaining_attempts:int,
 *     payload:?array<string, mixed>,
 *     user_id:?int
 * }
 */
function verifyAuthOtpChallenge(
    PDO $pdo,
    int $challengeId,
    string $purpose,
    string $email,
    string $otpInput,
    int $maxAttempts = AUTH_OTP_MAX_ATTEMPTS
): array {
    $normalizedEmail = strtolower(trim($email));
    $otpInput        = trim($otpInput);
    $maxAttempts     = max(1, $maxAttempts);

    if ($challengeId <= 0 || !in_array($purpose, AUTH_OTP_VALID_PURPOSES, true) || $normalizedEmail === '') {
        return [
            'ok'                 => false,
            'error'              => 'Phiên xác thực OTP không hợp lệ hoặc đã hết hạn.',
            'locked'             => true,
            'remaining_attempts' => 0,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    $stmt = $pdo->prepare(
        'SELECT id, purpose, user_id, email, otp_hash, payload_json, attempts, consumed_at,
                (expires_at <= NOW()) AS is_expired
         FROM auth_otps
         WHERE id = :id AND purpose = :purpose AND email = :email
         LIMIT 1'
    );
    $stmt->execute([
        ':id'      => $challengeId,
        ':purpose' => $purpose,
        ':email'   => $normalizedEmail,
    ]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);

    if (!$row) {
        return [
            'ok'                 => false,
            'error'              => 'Không tìm thấy phiên OTP. Vui lòng yêu cầu gửi lại mã.',
            'locked'             => true,
            'remaining_attempts' => 0,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    if ($row['consumed_at'] !== null) {
        return [
            'ok'                 => false,
            'error'              => 'Mã OTP này đã được sử dụng hoặc đã bị thay thế. Vui lòng lấy mã mới.',
            'locked'             => true,
            'remaining_attempts' => 0,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    if ((int) ($row['is_expired'] ?? 0) === 1) {
        $pdo->prepare('UPDATE auth_otps SET consumed_at = NOW() WHERE id = :id AND consumed_at IS NULL')
            ->execute([':id' => $challengeId]);
        return [
            'ok'                 => false,
            'error'              => 'Mã OTP đã hết hạn (quá 5 phút). Vui lòng nhấn "Gửi lại mã OTP".',
            'locked'             => true,
            'remaining_attempts' => 0,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    $currentAttempts = (int) ($row['attempts'] ?? 0);
    if ($currentAttempts >= $maxAttempts) {
        $pdo->prepare('UPDATE auth_otps SET consumed_at = NOW() WHERE id = :id AND consumed_at IS NULL')
            ->execute([':id' => $challengeId]);
        return [
            'ok'                 => false,
            'error'              => 'Bạn đã nhập sai OTP quá số lần cho phép. Vui lòng yêu cầu mã mới.',
            'locked'             => true,
            'remaining_attempts' => 0,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    if (preg_match('/^\d{6}$/', $otpInput) !== 1) {
        return [
            'ok'                 => false,
            'error'              => 'Vui lòng nhập đầy đủ mã OTP gồm 6 chữ số.',
            'locked'             => false,
            'remaining_attempts' => max(0, $maxAttempts - $currentAttempts),
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    $expectedHash = (string) $row['otp_hash'];
    $actualHash   = hashAuthOtp($otpInput, $purpose, $normalizedEmail);

    if (!hash_equals($expectedHash, $actualHash)) {
        $newAttempts = $currentAttempts + 1;
        $remaining   = max(0, $maxAttempts - $newAttempts);
        $isNowLocked = ($newAttempts >= $maxAttempts);

        if ($isNowLocked) {
            $pdo->prepare('UPDATE auth_otps SET attempts = :att, consumed_at = NOW() WHERE id = :id')
                ->execute([':att' => $newAttempts, ':id' => $challengeId]);
            $msg = 'Bạn đã nhập sai mã OTP ' . $maxAttempts . ' lần. Mã đã bị vô hiệu hóa, vui lòng nhấn "Gửi lại mã OTP".';
        } else {
            $pdo->prepare('UPDATE auth_otps SET attempts = :att WHERE id = :id')
                ->execute([':att' => $newAttempts, ':id' => $challengeId]);
            $msg = "Mã OTP không chính xác. Bạn còn {$remaining} lần thử.";
        }

        return [
            'ok'                 => false,
            'error'              => $msg,
            'locked'             => $isNowLocked,
            'remaining_attempts' => $remaining,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    // Bảo đảm cập nhật nguyên tử (atomic) để mỗi OTP chỉ tiêu thụ đúng 1 lần
    $consumeStmt = $pdo->prepare(
        'UPDATE auth_otps SET consumed_at = NOW() WHERE id = :id AND consumed_at IS NULL'
    );
    $consumeStmt->execute([':id' => $challengeId]);
    if ($consumeStmt->rowCount() !== 1) {
        return [
            'ok'                 => false,
            'error'              => 'Mã OTP vừa được sử dụng. Vui lòng thực hiện lại.',
            'locked'             => true,
            'remaining_attempts' => 0,
            'payload'            => null,
            'user_id'            => null,
        ];
    }

    $decodedPayload = null;
    if (!empty($row['payload_json'])) {
        $tmp = json_decode((string) $row['payload_json'], true);
        if (is_array($tmp)) {
            $decodedPayload = $tmp;
        }
    }

    return [
        'ok'                 => true,
        'error'              => null,
        'locked'             => false,
        'remaining_attempts' => $maxAttempts - $currentAttempts,
        'payload'            => $decodedPayload,
        'user_id'            => $row['user_id'] !== null ? (int) $row['user_id'] : null,
    ];
}

/**
 * Hủy bỏ thử thách OTP hiện tại (khi người dùng nhấn Quay lại).
 */
function invalidateAuthOtpChallenge(PDO $pdo, int $challengeId): void
{
    if ($challengeId <= 0) {
        return;
    }
    $pdo->prepare('UPDATE auth_otps SET consumed_at = NOW() WHERE id = :id AND consumed_at IS NULL')
        ->execute([':id' => $challengeId]);
}
