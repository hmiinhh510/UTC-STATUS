<?php
declare(strict_types=1);

namespace Tests\Feature;

use PDO;
use RuntimeException;
use Tests\TestCase;

class AiAgentTest extends TestCase
{
    protected bool $useTransaction = false;

    private function postAiAgentJson(array $payload, array $sessionData = []): array
    {
        $rootDir    = realpath(__DIR__ . '/../..');
        $scriptPath = $rootDir . DIRECTORY_SEPARATOR . 'api' . DIRECTORY_SEPARATOR . 'ai_chat.php';
        $phpExe     = file_exists('C:\\xampp\\php\\php.exe') ? 'C:\\xampp\\php\\php.exe' : 'php';

        $jsonExport    = var_export((string) json_encode($payload, JSON_UNESCAPED_UNICODE), true);
        $postExport    = var_export($payload, true);
        $sessionExport = var_export($sessionData, true);
        $scriptExport  = var_export($scriptPath, true);
        $rootExport    = var_export($rootDir, true);

        $bootstrap = <<<PHP
<?php
chdir({$rootExport});
putenv('UTH_MAIL_DISABLE_SMTP=1');
error_reporting(E_ALL & ~E_NOTICE & ~E_WARNING);
\$_SERVER['REQUEST_METHOD'] = 'POST';
\$_SERVER['REMOTE_ADDR'] = '127.0.0.1';
\$_POST = {$postExport};
\$_REQUEST = \$_POST;

\$sData = {$sessionExport};
if (!empty(\$sData)) {
    if (session_status() === PHP_SESSION_NONE) {
        session_start();
    }
    foreach (\$sData as \$k => \$v) {
        \$_SESSION[\$k] = \$v;
    }
}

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
        $proc = proc_open([$phpExe], $descriptors, $pipes, $rootDir);
        if (!is_resource($proc)) {
            throw new RuntimeException('Cannot start PHP subprocess');
        }
        fwrite($pipes[0], $bootstrap);
        fclose($pipes[0]);
        $stdout = stream_get_contents($pipes[1]);
        $stderr = stream_get_contents($pipes[2]);
        fclose($pipes[1]);
        fclose($pipes[2]);
        proc_close($proc);

        $httpCode = 200;
        if (preg_match('/<!-- HTTP_STATUS:\s*(\d+)\s*-->/', $stdout, $m)) {
            $httpCode = (int) $m[1];
        }
        $clean = trim((string) preg_replace('/<!-- HTTP_STATUS:.*?-->\s*/s', '', $stdout));
        $json  = json_decode($clean, true);

        return [
            'http_code' => $httpCode,
            'stdout'    => $clean,
            'stderr'    => $stderr,
            'json'      => $json,
            'is_json'   => is_array($json),
        ];
    }

    public function testStudentAgentCreatesAndTracksRealFifoIncidentReport(): void
    {
        $studentSession = [
            'admin_id'       => 3,
            'admin_name'     => 'Sinh Viên Test',
            'admin_username' => 'sinhvien',
            'admin_role'     => 'student',
        ];

        $createdIds = [];
        try {
            // 1. Tạo báo cáo Wi-Fi bằng ngôn ngữ tự nhiên kèm vị trí Phòng A7.204
            $res = $this->postAiAgentJson([
                'message' => 'Báo lỗi Wifi eduroam mất kết nối ở Phòng A7.204',
            ], $studentSession);

            $this->assertTrue($res['is_json']);
            $this->assertSame(200, $res['http_code']);
            $this->assertTrue((bool) ($res['json']['agent_mode'] ?? false));
            $this->assertTrue((bool) ($res['json']['refresh_ui'] ?? false));
            $this->assertSame('create_incident_report', $res['json']['tool_traces'][0]['tool'] ?? '');
            $this->assertStringContainsString('ĐÃ TẠO BÁO CÁO SỰ CỐ THÀNH CÔNG', (string) ($res['json']['message'] ?? ''));

            $stmt = $this->pdo->query('SELECT id, location, service_id FROM incident_reports WHERE location LIKE "%A7.204%" ORDER BY id DESC LIMIT 1');
            $row = $stmt->fetch(PDO::FETCH_ASSOC);
            $this->assertTrue(is_array($row));
            $createdIds[] = (int) $row['id'];

            // 2. Hỏi tiến độ báo cáo của tôi
            $trackRes = $this->postAiAgentJson([
                'message' => 'Kiểm tra báo cáo của tôi',
            ], $studentSession);
            $this->assertSame(200, $trackRes['http_code']);
            $this->assertSame('check_my_reports', $trackRes['json']['tool_traces'][0]['tool'] ?? '');
            $this->assertStringContainsString('#' . $row['id'], (string) ($trackRes['json']['message'] ?? ''));

            // 3. Multi-turn slot filling khi quên nhập phòng Wi-Fi
            $askLoc = $this->postAiAgentJson([
                'message' => 'Báo lỗi Wifi eduroam không vào được mạng',
            ], $studentSession);
            $this->assertSame(200, $askLoc['http_code']);
            $this->assertSame('needs_input', $askLoc['json']['tool_traces'][0]['status'] ?? '');
            $this->assertFalse((bool) ($askLoc['json']['refresh_ui'] ?? true));

            $provideLoc = $this->postAiAgentJson([
                'message' => 'Phòng B2.105',
                'history' => [
                    ['role' => 'user', 'text' => 'Báo lỗi Wifi eduroam không vào được mạng'],
                    ['role' => 'bot', 'text' => (string) ($askLoc['json']['message'] ?? '')],
                ],
            ], $studentSession);
            $this->assertSame(200, $provideLoc['http_code']);
            $this->assertSame('create_incident_report', $provideLoc['json']['tool_traces'][0]['tool'] ?? '');
            $this->assertTrue((bool) ($provideLoc['json']['refresh_ui'] ?? false));

            $stmt2 = $this->pdo->query('SELECT id FROM incident_reports WHERE location LIKE "%B2.105%" ORDER BY id DESC LIMIT 1');
            $rid2 = (int) $stmt2->fetchColumn();
            $this->assertTrue($rid2 > 0);
            $createdIds[] = $rid2;
        } finally {
            foreach ($createdIds as $cid) {
                $this->pdo->prepare('DELETE FROM incident_reports WHERE id = :id')->execute([':id' => $cid]);
                $this->pdo->prepare('DELETE FROM activity_logs WHERE target_type = "incident_report" AND target_id = :id')->execute([':id' => $cid]);
            }
        }
    }

    public function testStudentAgentBlocksAdminCommandsViaRbac(): void
    {
        $studentSession = [
            'admin_id'       => 3,
            'admin_name'     => 'Sinh Viên Test',
            'admin_username' => 'sinhvien',
            'admin_role'     => 'student',
        ];

        $res1 = $this->postAiAgentJson([
            'message' => 'Chuyển dịch vụ LMS Moodle sang bảo trì',
        ], $studentSession);
        $this->assertSame(200, $res1['http_code']);
        $this->assertSame('denied', $res1['json']['tool_traces'][0]['status'] ?? '');
        $this->assertNull($res1['json']['pending_confirmation'] ?? null);

        $res2 = $this->postAiAgentJson([
            'message' => 'Bật khóa bảo trì tổng',
        ], $studentSession);
        $this->assertSame(200, $res2['http_code']);
        $this->assertSame('denied', $res2['json']['tool_traces'][0]['status'] ?? '');
        $this->assertNull($res2['json']['pending_confirmation'] ?? null);
    }

    public function testAdminAgentConfirmationFlowAndExecution(): void
    {
        require_once __DIR__ . '/../../config/maintenance_lock.php';

        $adminSession = [
            'admin_id'       => 1,
            'admin_name'     => 'Admin',
            'admin_username' => 'admin',
            'admin_role'     => 'admin',
        ];

        $svc = $this->pdo->query('SELECT id, name, status FROM services WHERE name LIKE "%Thư viện%" LIMIT 1')->fetch(PDO::FETCH_ASSOC);
        $this->assertTrue(is_array($svc));
        $svcId      = (int) $svc['id'];
        $origStatus = (string) $svc['status'];
        $targetSt   = ($origStatus === 'maintenance') ? 'operational' : 'maintenance';
        $cmdTxt     = $targetSt === 'maintenance'
            ? 'Chuyển dịch vụ Thư viện số sang bảo trì'
            : 'Chuyển dịch vụ Thư viện số sang hoạt động tốt';

        try {
            // 1. Admin xem báo cáo tổng quan và hàng đợi FIFO
            $health = $this->postAiAgentJson(['message' => 'Báo cáo tổng quan hệ thống hôm nay'], $adminSession);
            $this->assertSame(200, $health['http_code']);
            $this->assertSame('get_system_health_report', $health['json']['tool_traces'][0]['tool'] ?? '');

            // 2. Yêu cầu đổi trạng thái dịch vụ -> trả về thẻ xác nhận có chữ ký HMAC (chưa ghi DB)
            $propose = $this->postAiAgentJson(['message' => $cmdTxt], $adminSession);
            $this->assertSame(200, $propose['http_code']);
            $confirm = $propose['json']['pending_confirmation'] ?? null;
            $this->assertTrue(is_array($confirm) && !empty($confirm['token']));
            $this->assertSame($origStatus, $this->pdo->query("SELECT status FROM services WHERE id = {$svcId}")->fetchColumn());

            // 3. Token giả mạo phải bị từ chối HTTP 400
            $tampered = $confirm;
            $tampered['token'] = str_repeat('a', 64);
            $badExec = $this->postAiAgentJson(['confirm_action' => $tampered], $adminSession);
            $this->assertSame(400, $badExec['http_code']);
            $this->assertFalse((bool) ($badExec['json']['success'] ?? true));

            // 4. Token hợp lệ thực thi thành công & refresh_ui = true
            $goodExec = $this->postAiAgentJson(['confirm_action' => $confirm], $adminSession);
            $this->assertSame(200, $goodExec['http_code']);
            $this->assertTrue((bool) ($goodExec['json']['success'] ?? false));
            $this->assertTrue((bool) ($goodExec['json']['refresh_ui'] ?? false));
            $this->assertSame($targetSt, $this->pdo->query("SELECT status FROM services WHERE id = {$svcId}")->fetchColumn());
        } finally {
            $this->pdo->prepare('UPDATE services SET status = :st WHERE id = :id')->execute([':st' => $origStatus, ':id' => $svcId]);
        }
    }
}
