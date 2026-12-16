<?php
/**
 * UTH STATUS – Xác thực Bearer Token cho Ứng dụng Di động Native Android
 * File: config/mobile_auth.php
 */

declare(strict_types=1);

require_once __DIR__ . '/account_expiry.php';

/**
 * Đảm bảo bảng `mobile_api_tokens` tồn tại mà không gây implicit commit trong transaction kiểm thử.
 */
function ensureMobileApiTokensTable(PDO $pdo): bool
{
    static $ensured = false;
    if ($ensured) {
        return true;
    }

    try {
        $chk = $pdo->query(
            "SELECT 1 FROM information_schema.tables
             WHERE table_schema = DATABASE() AND table_name = 'mobile_api_tokens' LIMIT 1"
        );
        if ($chk && $chk->fetchColumn() !== false) {
            $ensured = true;
            return true;
        }

        if ($pdo->inTransaction()) {
            return false;
        }

        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `mobile_api_tokens` (
                `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                `user_id`      INT UNSIGNED NOT NULL,
                `token_hash`   CHAR(64) NOT NULL,
                `device_name`  VARCHAR(120) NOT NULL DEFAULT 'UTH Android App',
                `expires_at`   DATETIME NOT NULL,
                `last_used_at` DATETIME DEFAULT NULL,
                `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (`id`),
                UNIQUE KEY `uq_mobile_token_hash` (`token_hash`),
                KEY `idx_mobile_tokens_user` (`user_id`),
                KEY `idx_mobile_tokens_expires` (`expires_at`),
                CONSTRAINT `fk_mobile_tokens_user`
                    FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
                    ON DELETE CASCADE ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $ensured = true;
        return true;
    } catch (Throwable $e) {
        error_log('[Mobile Token Schema Error] ' . $e->getMessage());
        return false;
    }
}

/**
 * Trích xuất Bearer Token từ Header HTTP Authorization hoặc X-Auth-Token.
 */
function extractBearerTokenFromRequest(): ?string
{
    $candidates = [];

    if (!empty($_SERVER['HTTP_AUTHORIZATION'])) {
        $candidates[] = (string) $_SERVER['HTTP_AUTHORIZATION'];
    }
    if (!empty($_SERVER['REDIRECT_HTTP_AUTHORIZATION'])) {
        $candidates[] = (string) $_SERVER['REDIRECT_HTTP_AUTHORIZATION'];
    }
    if (!empty($_SERVER['HTTP_X_AUTH_TOKEN'])) {
        $candidates[] = (string) $_SERVER['HTTP_X_AUTH_TOKEN'];
    }

    if (function_exists('getallheaders')) {
        $headers = @getallheaders();
        if (is_array($headers)) {
            foreach ($headers as $key => $val) {
                $lk = strtolower((string) $key);
                if ($lk === 'authorization' || $lk === 'x-auth-token') {
                    $candidates[] = (string) $val;
                }
            }
        }
    }

    foreach ($candidates as $raw) {
        $raw = trim($raw);
        if ($raw === '') {
            continue;
        }
        if (stripos($raw, 'Bearer ') === 0) {
            $token = trim(substr($raw, 7));
            if ($token !== '') {
                return $token;
            }
        } else {
            return $raw;
        }
    }

    return null;
}

/**
 * Phát hành token truy cập mới cho phiên làm việc trên thiết bị di động.
 */
function issueMobileApiToken(
    PDO $pdo,
    int $userId,
    string $deviceName = 'UTH Android App',
    int $ttlDays = 30
): string {
    if (!ensureMobileApiTokensTable($pdo)) {
        throw new RuntimeException('Không thể khởi tạo bảng mobile_api_tokens.');
    }

    $ttlDays = max(1, min(90, $ttlDays));
    $cleanDevice = mb_substr(trim($deviceName) ?: 'UTH Android App', 0, 120);

    try {
        $purge = $pdo->prepare('DELETE FROM mobile_api_tokens WHERE user_id = :uid AND expires_at <= NOW()');
        $purge->execute([':uid' => $userId]);
    } catch (Throwable $e) {
        error_log('[Mobile Token Purge Error] ' . $e->getMessage());
    }

    $rawToken  = bin2hex(random_bytes(32));
    $tokenHash = hash('sha256', $rawToken);

    $stmt = $pdo->prepare(
        'INSERT INTO mobile_api_tokens (user_id, token_hash, device_name, expires_at, last_used_at, created_at)
         VALUES (:uid, :th, :dev, DATE_ADD(NOW(), INTERVAL :days DAY), NOW(), NOW())'
    );
    $stmt->bindValue(':uid', $userId, PDO::PARAM_INT);
    $stmt->bindValue(':th', $tokenHash, PDO::PARAM_STR);
    $stmt->bindValue(':dev', $cleanDevice, PDO::PARAM_STR);
    $stmt->bindValue(':days', $ttlDays, PDO::PARAM_INT);
    $stmt->execute();

    return $rawToken;
}

/**
 * Xác thực Bearer Token từ request hiện tại và đồng bộ vào $_SESSION để tương thích toàn bộ API sẵn có.
 *
 * @return ?array<string, mixed>
 */
function authenticateBearerToken(PDO $pdo, ?string $tokenOverride = null): ?array
{
    $rawToken = $tokenOverride !== null ? trim($tokenOverride) : extractBearerTokenFromRequest();
    if ($rawToken === null || $rawToken === '') {
        return null;
    }

    if (!ensureMobileApiTokensTable($pdo)) {
        return null;
    }

    ensureUsersExpiryColumn($pdo);

    try {
        $tokenHash = hash('sha256', $rawToken);
        $stmt = $pdo->prepare(
            'SELECT t.id AS token_id, u.id, u.username, u.full_name, u.email, u.role, u.status, u.expires_at
             FROM mobile_api_tokens t
             INNER JOIN users u ON u.id = t.user_id
             WHERE t.token_hash = :th AND t.expires_at > NOW()
             LIMIT 1'
        );
        $stmt->execute([':th' => $tokenHash]);
        $row = $stmt->fetch(PDO::FETCH_ASSOC);

        if (!$row || ($row['status'] ?? 'active') !== 'active') {
            return null;
        }

        if (($row['role'] ?? '') === 'student' && !empty($row['expires_at'])) {
            $expTs = strtotime((string) $row['expires_at']);
            if ($expTs !== false && $expTs <= time()) {
                return null;
            }
        }

        $upd = $pdo->prepare('UPDATE mobile_api_tokens SET last_used_at = NOW() WHERE id = :tid');
        $upd->execute([':tid' => (int) $row['token_id']]);

        $_SESSION['admin_id']       = (int) $row['id'];
        $_SESSION['admin_name']     = !empty($row['full_name']) ? (string) $row['full_name'] : (string) $row['username'];
        $_SESSION['admin_username'] = (string) $row['username'];
        $_SESSION['admin_role']     = (string) $row['role'];

        return [
            'id'         => (int) $row['id'],
            'username'   => (string) $row['username'],
            'full_name'  => (string) ($row['full_name'] ?? ''),
            'email'      => (string) $row['email'],
            'role'       => (string) $row['role'],
            'status'     => (string) ($row['status'] ?? 'active'),
            'expires_at' => $row['expires_at'] !== null ? (string) $row['expires_at'] : null,
        ];
    } catch (Throwable $e) {
        error_log('[Mobile Token Auth Error] ' . $e->getMessage());
        return null;
    }
}

/**
 * Thu hồi 1 Bearer Token khi người dùng đăng xuất trên app.
 */
function revokeMobileApiToken(PDO $pdo, string $rawToken): void
{
    $rawToken = trim($rawToken);
    if ($rawToken === '' || !ensureMobileApiTokensTable($pdo)) {
        return;
    }
    $stmt = $pdo->prepare('DELETE FROM mobile_api_tokens WHERE token_hash = :th');
    $stmt->execute([':th' => hash('sha256', $rawToken)]);
}

/**
 * Thu hồi toàn bộ Bearer Token của người dùng (ví dụ sau khi đặt lại mật khẩu).
 */
function revokeAllUserMobileTokens(PDO $pdo, int $userId): void
{
    if ($userId <= 0 || !ensureMobileApiTokensTable($pdo)) {
        return;
    }
    $stmt = $pdo->prepare('DELETE FROM mobile_api_tokens WHERE user_id = :uid');
    $stmt->execute([':uid' => $userId]);
}
