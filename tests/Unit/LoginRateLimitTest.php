<?php
declare(strict_types=1);

namespace Tests\Unit;

use Tests\TestCase;

class LoginRateLimitTest extends TestCase {
    public function setUp(): void {
        parent::setUp();
        require_once __DIR__ . '/../../config/login_rate_limit.php';
    }

    public function testFiveFailuresLockOnlyTheMatchingIdentifierAndIp(): void {
        $identifier = 'limit-' . bin2hex(random_bytes(8));
        $ipAddress = '192.0.2.10';

        for ($attempt = 1; $attempt < LOGIN_RATE_LIMIT_MAX_ATTEMPTS; $attempt++) {
            $this->assertSame(0, recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress));
        }

        $lockoutSeconds = recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress);

        $this->assertGreaterThanOrEqual(290, $lockoutSeconds);
        $this->assertLessThanOrEqual(LOGIN_RATE_LIMIT_LOCKOUT_SECONDS, $lockoutSeconds);
        $this->assertGreaterThanOrEqual(1, getLoginLockoutSeconds($this->pdo, $identifier, $ipAddress));
        $this->assertSame(0, getLoginLockoutSeconds($this->pdo, $identifier, '192.0.2.11'));
    }

    public function testSuccessfulLoginCanClearFailedAttempts(): void {
        $identifier = 'clear-' . bin2hex(random_bytes(8));
        $ipAddress = '192.0.2.12';
        recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress);
        recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress);

        clearFailedLoginAttempts($this->pdo, $identifier, $ipAddress);

        $this->assertSame(0, getLoginLockoutSeconds($this->pdo, $identifier, $ipAddress));
        $this->assertSame(0, recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress));
    }

    public function testFailureWindowResetsAfterFifteenMinutes(): void {
        $identifier = 'window-' . bin2hex(random_bytes(8));
        $ipAddress = '192.0.2.13';
        for ($attempt = 0; $attempt < 4; $attempt++) {
            recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress);
        }

        $stmt = $this->pdo->prepare(
            'UPDATE login_attempts
             SET window_started_at = DATE_SUB(NOW(), INTERVAL 16 MINUTE)
             WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
        );
        $stmt->execute([
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);

        $this->assertSame(0, recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress));
        $count = $this->pdo->prepare(
            'SELECT failed_attempts FROM login_attempts
             WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
        );
        $count->execute([
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);
        $this->assertSame(1, (int) $count->fetchColumn());
    }

    public function testExpiredLockStartsANewFailureWindow(): void {
        $identifier = 'expire-' . bin2hex(random_bytes(8));
        $ipAddress = '192.0.2.14';
        for ($attempt = 0; $attempt < LOGIN_RATE_LIMIT_MAX_ATTEMPTS; $attempt++) {
            recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress);
        }

        $stmt = $this->pdo->prepare(
            'UPDATE login_attempts
             SET locked_until = DATE_SUB(NOW(), INTERVAL 1 SECOND)
             WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
        );
        $stmt->execute([
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);

        $this->assertSame(0, recordFailedLoginAttempt($this->pdo, $identifier, $ipAddress));
        $count = $this->pdo->prepare(
            'SELECT failed_attempts FROM login_attempts
             WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
        );
        $count->execute([
            ':identifier_hash' => loginRateLimitHash($identifier),
            ':ip_address' => $ipAddress,
        ]);
        $this->assertSame(1, (int) $count->fetchColumn());
    }
}
