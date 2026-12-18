<?php
declare(strict_types=1);

namespace Tests\Feature;

use PDO;
use Tests\TestCase;

class ItChannelAndDownloadTest extends TestCase
{
    protected bool $useTransaction = false;

    public function testItChannelInboundWebhookStudentFeedAndBellNotifications(): void
    {
        require_once __DIR__ . '/../../config/it_channel.php';
        ensureItChannelAnnouncementsTable($this->pdo);
        $cfg = getItChannelConfig($this->pdo);
        $key = (string) ($cfg['webhook_key'] ?? '');
        $this->assertTrue($key !== '');

        $extRef = 'QA-ITC-' . time();
        $createdId = 0;

        try {
            // 1. Gửi bản tin từ Bộ phận CNTT bằng channel_key hợp lệ (không cần đăng nhập session)
            $postRes = $this->callEndpoint('api/it_channel.php', [], [
                'channel_key'    => $key,
                'source_channel' => 'noc_monitor',
                'source_name'    => 'Trung tâm CNTT QA',
                'category'       => 'warning',
                'priority'       => 'high',
                'title'          => 'QA Bảo trì đường truyền Wifi Khu A7',
                'content'        => 'Kênh CNTT thông báo tạm ngưng 15 phút để tối ưu phát sóng.',
                'external_ref'   => $extRef,
                'auto_publish'   => true,
            ], [], 'POST');

            $this->assertTrue($postRes['is_json']);
            $this->assertSame(201, $postRes['http_code']);
            $this->assertTrue((bool) ($postRes['json']['success'] ?? false));
            $createdId = (int) ($postRes['json']['announcement_id'] ?? 0);
            $this->assertTrue($createdId > 0);

            // 2. Sinh viên GET /api/it_channel.php thấy tin đã phát hành
            $studentSession = ['admin_id' => 3, 'admin_name' => 'Sinh viên QA', 'admin_role' => 'student'];
            $stuGet = $this->callEndpoint('api/it_channel.php', [], [], $studentSession, 'GET');
            $this->assertSame(200, $stuGet['http_code']);
            $matched = array_values(array_filter(
                $stuGet['json']['announcements'] ?? [],
                fn($a) => (int) ($a['id'] ?? 0) === $createdId
            ));
            $this->assertSame(1, count($matched));
            $this->assertSame('QA Bảo trì đường truyền Wifi Khu A7', $matched[0]['title'] ?? '');

            // 3. Trung tâm chuông thông báo (my_reports.php?include_notifications=1) có bản tin Bộ phận CNTT
            $bellRes = $this->callEndpoint('api/my_reports.php', ['include_notifications' => '1'], [], $studentSession, 'GET');
            $this->assertSame(200, $bellRes['http_code']);
            $itNotifs = array_values(array_filter(
                $bellRes['json']['notifications'] ?? [],
                fn($n) => ($n['category'] ?? '') === 'it_channel' && str_contains((string) ($n['title'] ?? ''), 'QA Bảo trì đường truyền Wifi Khu A7')
            ));
            $this->assertTrue(count($itNotifs) >= 1);

            // 4. Admin lưu trữ tin -> Sinh viên không còn thấy tin đã lưu trữ
            unset($_SERVER['HTTP_X_IT_CHANNEL_KEY']);
            $adminSession = ['admin_id' => 1, 'admin_name' => 'Admin', 'admin_role' => 'admin'];
            $archRes = $this->callEndpoint('api/it_channel.php', [], [
                'action'          => 'update_status',
                'announcement_id' => $createdId,
                'status'          => 'archived',
            ], $adminSession, 'POST');
            $this->assertSame(200, $archRes['http_code']);

            $stuGetAfter = $this->callEndpoint('api/it_channel.php', [], [], $studentSession, 'GET');
            $stillThere = array_values(array_filter(
                $stuGetAfter['json']['announcements'] ?? [],
                fn($a) => (int) ($a['id'] ?? 0) === $createdId
            ));
            $this->assertSame(0, count($stillThere));
        } finally {
            unset($_SERVER['HTTP_X_IT_CHANNEL_KEY']);
            if ($createdId > 0) {
                $this->pdo->prepare('DELETE FROM it_channel_announcements WHERE id = :id')->execute([':id' => $createdId]);
                $this->pdo->prepare('DELETE FROM activity_logs WHERE target_type = "it_channel" AND target_id = :id')->execute([':id' => $createdId]);
            }
        }
    }

    public function testDownloadAppPageAndIosMobileconfigProfileAndUiHooks(): void
    {
        $dlPage = $this->callEndpoint('download_app.php');
        $this->assertSame(200, $dlPage['http_code']);
        $this->assertStringContainsString('Android', $dlPage['stdout']);
        $this->assertStringContainsString('iOS', $dlPage['stdout']);
        $this->assertStringContainsString('download_app.php?download=android', $dlPage['stdout']);
        $this->assertStringContainsString('download_app.php?download=ios_profile', $dlPage['stdout']);

        $iosProfile = $this->callEndpoint('download_app.php', ['download' => 'ios_profile']);
        $this->assertSame(200, $iosProfile['http_code']);
        $this->assertStringContainsString('com.apple.webClip.managed', $iosProfile['stdout']);
        $this->assertStringContainsString('UTH STATUS', $iosProfile['stdout']);

        $loginHtml = $this->callEndpoint('admin/login.php')['stdout'];
        $this->assertStringContainsString('download_app.php', $loginHtml);
        $this->assertStringContainsString('manual_reset_request', $loginHtml);

        $stuHtml = $this->callEndpoint('index.php', [], [], [
            'admin_id'   => 3,
            'admin_name' => 'Sinh viên QA',
            'admin_role' => 'student',
        ], 'GET')['stdout'];
        $this->assertStringContainsString('btnNavDownloadApp', $stuHtml);
        $this->assertStringContainsString('modalDownloadApp', $stuHtml);
        $this->assertStringContainsString('itChannelFeedSection', $stuHtml);

        $adminHtml = $this->callEndpoint('admin/index.php', [], [], [
            'admin_id'   => 1,
            'admin_name' => 'Admin',
            'admin_role' => 'admin',
        ], 'GET')['stdout'];
        $this->assertStringContainsString('tab-it-channel', $adminHtml);
        $this->assertStringContainsString('Kênh Tin CNTT', $adminHtml);
    }

    public function testManualPasswordResetFallbackCreatesRequestForAdmin(): void
    {
        $student = $this->pdo->query("SELECT id, username FROM users WHERE role = 'student' AND status = 'active' LIMIT 1")->fetch(PDO::FETCH_ASSOC);
        $this->assertTrue(is_array($student) && (int) ($student['id'] ?? 0) > 0);
        $uid = (int) $student['id'];
        $uname = (string) $student['username'];
        $contactEmail = 'qa_fallback_' . time() . '@gmail.com';

        // Dọn sẵn pending nếu có cho user test
        $this->pdo->prepare("DELETE FROM password_reset_requests WHERE user_id = :uid AND status = 'pending'")->execute([':uid' => $uid]);

        try {
            $csrf = bin2hex(random_bytes(32));
            $this->callEndpoint('admin/login.php', [], [
                'csrf_token'    => $csrf,
                'action'        => 'manual_reset_request',
                'username'      => $uname,
                'contact_email' => $contactEmail,
                'reason'        => 'QA test mất quyền truy cập email cũ',
            ], ['csrf_token' => $csrf], 'POST');

            $chk = $this->pdo->prepare("SELECT COUNT(*) FROM password_reset_requests WHERE user_id = :uid AND email = :em AND status = 'pending'");
            $chk->execute([':uid' => $uid, ':em' => $contactEmail]);
            $this->assertSame(1, (int) $chk->fetchColumn());
        } finally {
            $this->pdo->prepare('DELETE FROM password_reset_requests WHERE user_id = :uid AND email = :em')->execute([':uid' => $uid, ':em' => $contactEmail]);
            $this->pdo->prepare("DELETE FROM activity_logs WHERE action = 'manual_reset_requested' AND details LIKE :pat")->execute([':pat' => "%{$contactEmail}%"]);
        }
    }
}
