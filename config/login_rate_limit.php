<?php
declare(strict_types=1);

const LOGIN_RATE_LIMIT_MAX_ATTEMPTS = 5;
const LOGIN_RATE_LIMIT_WINDOW_SECONDS = 900;
const LOGIN_RATE_LIMIT_LOCKOUT_SECONDS = 300;

function loginRateLimitHash(string $identifier): string {
    return hash('sha256', strtolower(trim($identifier)));
}

function getLoginLockoutSeconds(PDO $pdo, string $identifier, string $ipAddress): int {
    $stmt = $pdo->prepare(
        'SELECT CASE
            WHEN locked_until > NOW() THEN GREATEST(TIMESTAMPDIFF(SECOND, NOW(), locked_until), 1)
            ELSE 0
         END
         FROM login_attempts
         WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
    );
    $stmt->execute([
        ':identifier_hash' => loginRateLimitHash($identifier),
        ':ip_address' => $ipAddress,
    ]);

    return max(0, (int) $stmt->fetchColumn());
}

function recordFailedLoginAttempt(PDO $pdo, string $identifier, string $ipAddress): int {
    $ownsTransaction = !$pdo->inTransaction();
    if ($ownsTransaction) {
        $pdo->beginTransaction();
    }

    try {
        $cleanup = $pdo->prepare(
            'DELETE FROM login_attempts
             WHERE updated_at < DATE_SUB(NOW(), INTERVAL 1 DAY)
             LIMIT 100'
        );
        $cleanup->execute();

        $insert = $pdo->prepare(
            'INSERT INTO login_attempts
                (identifier_hash, ip_address, failed_attempts, window_started_at, locked_until, updated_at)
             VALUES (:identifier_hash, :ip_address, 0, NOW(), NULL, NOW())
             ON DUPLICATE KEY UPDATE identifier_hash = identifier_hash'
        );
        $insert->execute([
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);

        $select = $pdo->prepare(
            'SELECT failed_attempts, window_started_at, locked_until, NOW() AS database_now
             FROM login_attempts
             WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address
             FOR UPDATE'
        );
        $select->execute([
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);
        $attempt = $select->fetch();
        if (!$attempt) {
            throw new RuntimeException('Login attempt record could not be loaded.');
        }

        $timezone = new DateTimeZone(date_default_timezone_get());
        $now = new DateTimeImmutable($attempt['database_now'], $timezone);
        $windowStartedAt = new DateTimeImmutable($attempt['window_started_at'], $timezone);
        $lockedUntil = $attempt['locked_until'] !== null
            ? new DateTimeImmutable($attempt['locked_until'], $timezone)
            : null;

        if ($lockedUntil !== null && $lockedUntil > $now) {
            if ($ownsTransaction) {
                $pdo->commit();
            }

            return max(1, $lockedUntil->getTimestamp() - $now->getTimestamp());
        }

        $lockExpired = $lockedUntil !== null;
        $windowExpired = ($now->getTimestamp() - $windowStartedAt->getTimestamp())
            >= LOGIN_RATE_LIMIT_WINDOW_SECONDS;
        $resetWindow = $lockExpired || $windowExpired;
        $failedAttempts = $resetWindow ? 1 : (int) $attempt['failed_attempts'] + 1;
        $isLocked = $failedAttempts >= LOGIN_RATE_LIMIT_MAX_ATTEMPTS;

        $update = $pdo->prepare(
            'UPDATE login_attempts
             SET failed_attempts = :failed_attempts,
                 window_started_at = CASE WHEN :reset_window = 1 THEN NOW() ELSE window_started_at END,
                 locked_until = CASE WHEN :is_locked = 1
                    THEN DATE_ADD(NOW(), INTERVAL 5 MINUTE)
                    ELSE NULL
                 END,
                 updated_at = NOW()
             WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
        );
        $update->execute([
            ':failed_attempts' => $failedAttempts,
            ':reset_window' => $resetWindow ? 1 : 0,
            ':is_locked' => $isLocked ? 1 : 0,
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);

        if ($ownsTransaction) {
            $pdo->commit();
        }
    } catch (Throwable $e) {
        if ($ownsTransaction && $pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }

    return getLoginLockoutSeconds($pdo, $identifier, $ipAddress);
}

function clearFailedLoginAttempts(PDO $pdo, string $identifier, string $ipAddress): void {
    $stmt = $pdo->prepare(
        'DELETE FROM login_attempts
         WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
    );
    $stmt->execute([
        ':identifier_hash' => loginRateLimitHash($identifier),
        ':ip_address' => $ipAddress,
    ]);
}
