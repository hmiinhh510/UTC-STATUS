<?php
declare(strict_types=1);

namespace Tests\Feature;

use Tests\TestCase;

class LoginRateLimitTest extends TestCase {
    protected bool $useTransaction = false;

    public function setUp(): void {
        parent::setUp();
        require_once __DIR__ . '/../../config/login_rate_limit.php';
    }

    public function testLoginEndpointLocksAfterFiveFailedAttemptsAndAuditsTheLockout(): void {
        $identifier = 'login-limit-' . bin2hex(random_bytes(8));
        $ipAddress = '127.0.0.1';
        $csrfToken = bin2hex(random_bytes(32));

        try {
            for ($attempt = 0; $attempt < LOGIN_RATE_LIMIT_MAX_ATTEMPTS; $attempt++) {
                $this->callEndpoint(
                    'admin/login.php',
                    [],
                    [
                        'action' => 'login',
                        'account' => $identifier,
                        'password' => 'incorrect-password',
                        'csrf_token' => $csrfToken,
                    ],
                    ['csrf_token' => $csrfToken],
                    'POST'
                );
            }

            $this->assertGreaterThanOrEqual(
                290,
                getLoginLockoutSeconds($this->pdo, $identifier, $ipAddress)
            );

            $audit = $this->pdo->prepare(
                'SELECT COUNT(*) FROM activity_logs
                 WHERE username = :username AND action = :action'
            );
            $audit->execute([
                ':username' => $identifier,
                ':action' => 'login_rate_limited',
            ]);
            $this->assertGreaterThanOrEqual(1, (int) $audit->fetchColumn());

            $blockedResponse = $this->callEndpoint(
                'admin/login.php',
                [],
                [
                    'action' => 'login',
                    'account' => $identifier,
                    'password' => 'incorrect-password',
                    'csrf_token' => $csrfToken,
                ],
                ['csrf_token' => $csrfToken],
                'POST'
            );
            $this->assertFalse(
                str_contains($blockedResponse['stdout'], 'Tên đăng nhập hoặc Email'),
                'Rate-limited requests must be rejected before the login form is rendered.'
            );
        } finally {
            $deleteAttempts = $this->pdo->prepare(
                'DELETE FROM login_attempts
                 WHERE identifier_hash = :identifier_hash AND ip_address = :ip_address'
            );
            $deleteAttempts->execute([
                ':identifier_hash' => loginRateLimitHash($identifier),
                ':ip_address' => $ipAddress,
            ]);
            $deleteAudit = $this->pdo->prepare(
                'DELETE FROM activity_logs
                 WHERE username = :username AND action IN (:failed_action, :limited_action)'
            );
            $deleteAudit->execute([
                ':username' => $identifier,
                ':failed_action' => 'login_failed',
                ':limited_action' => 'login_rate_limited',
            ]);
        }
    }
}
