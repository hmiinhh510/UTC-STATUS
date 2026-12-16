<?php
declare(strict_types=1);

namespace Tests\Feature;

use PDO;
use RuntimeException;
use Tests\TestCase;

class MobileApiTest extends TestCase
{
    protected bool $useTransaction = false;

    /**
     * Gọi PHP endpoint kèm HTTP Authorization Bearer Header và/hoặc JSON body.
     *
     * @param array<string, mixed> $queryParams
     * @param array<string, mixed> $postParams
     */
    private function callEndpointWithBearer(
        string $relativePath,
        array $queryParams = [],
        array $postParams = [],
        string $method = 'GET',
        ?string $bearerToken = null
    ): array {
        $rootDir = realpath(__DIR__ . '/../..');
        $scriptPath = $rootDir . DIRECTORY_SEPARATOR . str_replace(['/', '\\'], DIRECTORY_SEPARATOR, ltrim($relativePath, '/\\'));
        if (!file_exists($scriptPath)) {
            throw new RuntimeException("Script not found: {$scriptPath}");
        }

        $phpExe = 'C:\\xampp\\php\\php.exe';
        if (!file_exists($phpExe)) {
            $phpExe = 'php';
        }

        $authExport   = var_export($bearerToken ? ('Bearer ' . $bearerToken) : '', true);
        $getExport    = var_export($queryParams, true);
        $postExport   = var_export($postParams, true);
        $methodExport = var_export(strtoupper($method), true);
        $scriptExport = var_export($scriptPath, true);
        $rootExport   = var_export($rootDir, true);

        $bootstrapCode = <<<PHP
<?php
chdir({$rootExport});
putenv('UTH_MAIL_DISABLE_SMTP=1');
error_reporting(E_ALL & ~E_NOTICE & ~E_WARNING);
\$_SERVER['REQUEST_METHOD'] = {$methodExport};
\$_SERVER['REMOTE_ADDR'] = '127.0.0.1';
if ({$authExport} !== '') {
    \$_SERVER['HTTP_AUTHORIZATION'] = {$authExport};
}
\$_GET  = {$getExport};
\$_POST = {$postExport};
\$_REQUEST = array_merge(\$_GET, \$_POST);

register_shutdown_function(function() {
    \$code = http_response_code();
    if (\$code === false || \$code === 0) {
        \$code = 200;
    }
    echo "\n<!-- HTTP_STATUS: {\$code} -->\n";
});

require {$scriptExport};
PHP;

        $descriptors = [0 => ['pipe', 'r'], 1 => ['pipe', 'w'], 2 => ['pipe', 'w']];
        $process = proc_open([$phpExe], $descriptors, $pipes, $rootDir);
        if (!is_resource($process)) {
            throw new RuntimeException("Cannot launch PHP subprocess for {$relativePath}");
        }

        fwrite($pipes[0], $bootstrapCode);
        fclose($pipes[0]);
        $stdout = stream_get_contents($pipes[1]);
        $stderr = stream_get_contents($pipes[2]);
        fclose($pipes[1]);
        fclose($pipes[2]);
        $exitCode = proc_close($process);

        $httpCode = 200;
        if (preg_match('/<!-- HTTP_STATUS:\s*(\d+)\s*-->/', $stdout, $m)) {
            $httpCode = (int) $m[1];
        }
        $cleanOutput = trim((string) preg_replace('/<!-- HTTP_STATUS:.*?-->\s*/s', '', $stdout));
        $json = json_decode($cleanOutput, true);

        return [
            'exit_code' => $exitCode,
            'http_code' => $httpCode,
            'stdout'    => $cleanOutput,
            'stderr'    => $stderr,
            'json'      => $json,
            'is_json'   => is_array($json),
        ];
    }

    public function testMobileAuthPublicInfoLoginBearerStatusAndLogoutFlow(): void
    {
        require_once __DIR__ . '/../../config/mobile_auth.php';
        ensureMobileApiTokensTable($this->pdo);

        // 1. Public info endpoint works without auth
        $pubRes = $this->callEndpointWithBearer('api/mobile_auth.php', ['action' => 'public_info'], [], 'GET');
        $this->assertTrue($pubRes['is_json']);
        $this->assertSame(200, $pubRes['http_code']);
        $this->assertTrue((bool) ($pubRes['json']['success'] ?? false));
        $this->assertTrue(isset($pubRes['json']['maintenance_lock']));

        // 2. Unauthenticated status.php returns 401
        $unauthStatus = $this->callEndpointWithBearer('api/status.php', [], [], 'GET');
        $this->assertSame(401, $unauthStatus['http_code']);

        // 3. Wrong password returns 401
        $badLogin = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
            'action'   => 'login',
            'account'  => 'sinhvien',
            'password' => 'WrongPassword123',
        ], 'POST');
        $this->assertSame(401, $badLogin['http_code']);
        $this->assertFalse((bool) ($badLogin['json']['success'] ?? true));

        // 4. Student login returns Bearer token and user details
        $loginRes = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
            'action'      => 'login',
            'account'     => 'sinhvien',
            'password'    => 'SinhVien@123',
            'device_name' => 'AndroidQA',
        ], 'POST');
        $this->assertTrue($loginRes['is_json']);
        $this->assertSame(200, $loginRes['http_code']);
        $this->assertTrue((bool) ($loginRes['json']['success'] ?? false));
        $studentToken = (string) ($loginRes['json']['token'] ?? '');
        $this->assertTrue(strlen($studentToken) >= 32);
        $this->assertSame('student', $loginRes['json']['user']['role'] ?? '');

        try {
            // 5. Bearer token authorizes GET /api/status.php and GET /api/mobile_auth.php?action=me
            $statusRes = $this->callEndpointWithBearer('api/status.php', [], [], 'GET', $studentToken);
            $this->assertSame(200, $statusRes['http_code']);
            $this->assertTrue(is_array($statusRes['json']['services'] ?? null));

            $meRes = $this->callEndpointWithBearer('api/mobile_auth.php', ['action' => 'me'], [], 'GET', $studentToken);
            $this->assertSame(200, $meRes['http_code']);
            $this->assertSame('sinhvien', $meRes['json']['user']['username'] ?? '');

            // 6. Student token cannot access mobile_admin.php (403)
            $forbiddenRes = $this->callEndpointWithBearer('api/mobile_admin.php', ['action' => 'dashboard'], [], 'GET', $studentToken);
            $this->assertSame(403, $forbiddenRes['http_code']);

            // 7. Logout revokes Bearer token
            $logoutRes = $this->callEndpointWithBearer('api/mobile_auth.php', [], ['action' => 'logout'], 'POST', $studentToken);
            $this->assertSame(200, $logoutRes['http_code']);
            $this->assertTrue((bool) ($logoutRes['json']['success'] ?? false));

            $afterLogoutStatus = $this->callEndpointWithBearer('api/status.php', [], [], 'GET', $studentToken);
            $this->assertSame(401, $afterLogoutStatus['http_code']);
        } finally {
            $this->pdo->prepare('DELETE FROM login_attempts WHERE identifier_hash = :h')
                ->execute([':h' => hash('sha256', 'sinhvien')]);
            if ($studentToken !== '') {
                revokeMobileApiToken($this->pdo, $studentToken);
            }
        }
    }

    public function testMobileRegisterAndForgotPasswordOtpFlows(): void
    {
        require_once __DIR__ . '/../../config/mobile_auth.php';
        ensureMobileApiTokensTable($this->pdo);

        $suffix   = substr((string) random_int(1000, 9999), 0, 4);
        $username = '225199' . $suffix;
        $fullName = 'Tran Minh Khoi';
        $email    = 'khoitm' . $suffix . '@ut.edu.vn';
        $otpLog   = __DIR__ . '/../../storage/otp_mail.log';

        try {
            // 1. Invalid email format rejected with suggested address
            $badEmailRes = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
                'action'    => 'register_request_otp',
                'full_name' => $fullName,
                'username'  => $username,
                'email'     => 'random@gmail.com',
                'password'  => 'Student@123',
            ], 'POST');
            $this->assertSame(422, $badEmailRes['http_code']);
            $this->assertSame($email, $badEmailRes['json']['suggested'] ?? null);

            // 2. Valid register OTP request
            $reqOtp = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
                'action'    => 'register_request_otp',
                'full_name' => $fullName,
                'username'  => $username,
                'email'     => $email,
                'password'  => 'Student@123',
            ], 'POST');
            $this->assertSame(200, $reqOtp['http_code']);
            $challengeId = (int) ($reqOtp['json']['challenge_id'] ?? 0);
            $this->assertTrue($challengeId > 0);

            $logLines = file_exists($otpLog) ? file($otpLog, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES) : [];
            $lastLine = end($logLines) ?: '';
            $this->assertStringContainsString($email, (string) $lastLine);
            preg_match('/OTP=(\d{6})/', (string) $lastLine, $otpMatch);
            $otpCode = $otpMatch[1] ?? '';
            $this->assertTrue(strlen($otpCode) === 6);

            // 3. Verify OTP creates user with 6-year expiry & issues token
            $verifyRes = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
                'action'       => 'register_verify_otp',
                'challenge_id' => $challengeId,
                'email'        => $email,
                'otp'          => $otpCode,
            ], 'POST');
            $this->assertSame(201, $verifyRes['http_code']);
            $this->assertTrue(!empty($verifyRes['json']['token']));
            $this->assertSame('student', $verifyRes['json']['user']['role'] ?? '');
            $this->assertTrue(!empty($verifyRes['json']['user']['expires_at']));

            // 4. Forgot password OTP flow
            $forgotReq = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
                'action'  => 'forgot_request_otp',
                'account' => $username,
                'email'   => $email,
            ], 'POST');
            $this->assertSame(200, $forgotReq['http_code']);
            $forgotChallengeId = (int) ($forgotReq['json']['challenge_id'] ?? 0);
            $this->assertTrue($forgotChallengeId > 0);

            $logLines2 = file($otpLog, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES);
            $lastLine2 = end($logLines2) ?: '';
            preg_match('/OTP=(\d{6})/', (string) $lastLine2, $otpMatch2);
            $forgotOtp = $otpMatch2[1] ?? '';
            $this->assertTrue(strlen($forgotOtp) === 6);

            $forgotVerify = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
                'action'       => 'forgot_verify_otp',
                'challenge_id' => $forgotChallengeId,
                'email'        => $email,
                'otp'          => $forgotOtp,
                'new_password' => 'NewPass@456',
            ], 'POST');
            $this->assertSame(200, $forgotVerify['http_code']);
            $this->assertTrue((bool) ($forgotVerify['json']['success'] ?? false));

            // 5. Login with new password works
            $reLogin = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
                'action'   => 'login',
                'account'  => $username,
                'password' => 'NewPass@456',
            ], 'POST');
            $this->assertSame(200, $reLogin['http_code']);
            $this->assertTrue(!empty($reLogin['json']['token']));
        } finally {
            $this->pdo->prepare('DELETE FROM auth_otps WHERE email = :em')->execute([':em' => $email]);
            $this->pdo->prepare('DELETE FROM users WHERE username = :un')->execute([':un' => $username]);
            $this->pdo->prepare('DELETE FROM activity_logs WHERE username = :un')->execute([':un' => $username]);
        }
    }

    public function testMobileAdminDashboardServiceUpdateMasterLockAndDeleteFifo(): void
    {
        require_once __DIR__ . '/../../config/mobile_auth.php';
        require_once __DIR__ . '/../../config/maintenance_lock.php';
        ensureMobileApiTokensTable($this->pdo);

        $adminLogin = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
            'action'   => 'login',
            'account'  => 'admin',
            'password' => 'Admin@123',
        ], 'POST');
        $this->assertSame(200, $adminLogin['http_code']);
        $adminToken = (string) ($adminLogin['json']['token'] ?? '');
        $this->assertSame('admin', $adminLogin['json']['user']['role'] ?? '');

        $studentLogin = $this->callEndpointWithBearer('api/mobile_auth.php', [], [
            'action'   => 'login',
            'account'  => 'sinhvien',
            'password' => 'SinhVien@123',
        ], 'POST');
        $this->assertSame(200, $studentLogin['http_code']);
        $studentToken = (string) ($studentLogin['json']['token'] ?? '');

        $svcRow = $this->pdo->query('SELECT id, status FROM services ORDER BY id ASC LIMIT 1')->fetch(PDO::FETCH_ASSOC);
        $svcId = (int) ($svcRow['id'] ?? 0);
        $origStatus = (string) ($svcRow['status'] ?? 'operational');
        $origLockSettings = getMaintenanceLockSettings($this->pdo);
        $tempReportId = 0;

        try {
            // 1. Admin dashboard works
            $dash = $this->callEndpointWithBearer('api/mobile_admin.php', ['action' => 'dashboard'], [], 'GET', $adminToken);
            $this->assertSame(200, $dash['http_code']);
            $this->assertTrue((bool) ($dash['json']['success'] ?? false));
            $this->assertTrue(count($dash['json']['services'] ?? []) >= 1);

            // 2. Update service status and restore
            $updSvc = $this->callEndpointWithBearer('api/mobile_admin.php', [], [
                'action'     => 'update_service_status',
                'service_id' => $svcId,
                'status'     => 'degraded',
            ], 'POST', $adminToken);
            $this->assertSame(200, $updSvc['http_code']);
            $this->assertSame('degraded', $this->pdo->query("SELECT status FROM services WHERE id = {$svcId}")->fetchColumn());

            // 3. Toggle Master Lock ON -> student receives HTTP 503 maintenance lock, admin still works
            $lockOn = $this->callEndpointWithBearer('api/mobile_admin.php', [], [
                'action' => 'toggle_master_lock',
                'locked' => true,
            ], 'POST', $adminToken);
            $this->assertSame(200, $lockOn['http_code']);
            $this->assertTrue((bool) ($lockOn['json']['maintenance_lock']['locked'] ?? false));

            $studentBlocked = $this->callEndpointWithBearer('api/status.php', [], [], 'GET', $studentToken);
            $this->assertSame(503, $studentBlocked['http_code']);
            $this->assertTrue((bool) ($studentBlocked['json']['locked'] ?? false));

            $adminStillWorks = $this->callEndpointWithBearer('api/mobile_admin.php', ['action' => 'dashboard'], [], 'GET', $adminToken);
            $this->assertSame(200, $adminStillWorks['http_code']);

            // 4. Toggle Master Lock OFF -> student works again
            $lockOff = $this->callEndpointWithBearer('api/mobile_admin.php', [], [
                'action' => 'toggle_master_lock',
                'locked' => false,
            ], 'POST', $adminToken);
            $this->assertSame(200, $lockOff['http_code']);
            $this->assertFalse((bool) ($lockOff['json']['maintenance_lock']['locked'] ?? true));

            // 5. Create & delete FIFO report
            $this->pdo->prepare(
                'INSERT INTO incident_reports (service_id, location, reporter_name, reporter_email, title, description, severity, status, created_at, updated_at)
                 VALUES (:sid, "QA Lab", "Sinh Vien QA", "sinhvien@student.uth.edu.vn", "Mobile QA Report", "Testing FIFO delete", "low", "pending", NOW(), NOW())'
            )->execute([':sid' => $svcId]);
            $tempReportId = (int) $this->pdo->lastInsertId();

            $delRes = $this->callEndpointWithBearer('api/mobile_admin.php', [], [
                'action'    => 'delete_fifo_report',
                'report_id' => $tempReportId,
            ], 'POST', $adminToken);
            $this->assertSame(200, $delRes['http_code']);
            $this->assertTrue((bool) ($delRes['json']['success'] ?? false));
        } finally {
            saveMaintenanceLockSettings($this->pdo, $origLockSettings, 1);
            $this->pdo->prepare('UPDATE services SET status = :st WHERE id = :id')->execute([':st' => $origStatus, ':id' => $svcId]);
            if ($tempReportId > 0) {
                $this->pdo->prepare('DELETE FROM incident_reports WHERE id = :id')->execute([':id' => $tempReportId]);
            }
            if ($adminToken !== '') {
                revokeMobileApiToken($this->pdo, $adminToken);
            }
            if ($studentToken !== '') {
                revokeMobileApiToken($this->pdo, $studentToken);
            }
        }
    }
}
