<?php
declare(strict_types=1);

namespace Tests\Unit;

use Tests\TestCase;

require_once __DIR__ . '/../../config/notifier.php';

class NotificationDispatcherTest extends TestCase
{
    private function dummySlackWebhook(string $tag, string $host = 'hooks.slack.com'): string
    {
        return 'https://' . $host . '/services/demo-team-' . $tag . '/demo-channel/unit-test';
    }

    public function testSlackWebhookUrlValidationBlocksUnsafeUrls(): void
    {
        $this->assertTrue(
            isValidSlackWebhookUrl($this->dummySlackWebhook('01'))
        );
        $this->assertTrue(
            isValidSlackWebhookUrl($this->dummySlackWebhook('gov', 'hooks.slack-gov.com'))
        );

        $unsafeUrls = [
            '',
            'http://hooks.slack.com/services/demo-team/demo-channel/unit-test',
            'https://127.0.0.1/services/demo-team/demo-channel/unit-test',
            'https://localhost/services/demo-team/demo-channel/unit-test',
            'https://evil.example.com/services/demo-team/demo-channel/unit-test',
            'https://user:pass@hooks.slack.com/services/demo-team/demo-channel/unit-test',
            'https://hooks.slack.com/api/chat.postMessage',
            'https://hooks.slack.com/services/',
        ];

        foreach ($unsafeUrls as $url) {
            $this->assertFalse(
                isValidSlackWebhookUrl($url),
                "URL Slack không hợp lệ hoặc có nguy cơ SSRF phải bị từ chối: {$url}"
            );
        }
    }

    public function testBuildNotificationEventContentCoversAllContractEvents(): void
    {
        $events = [
            'incident_created',
            'incident_updated',
            'incident_resolved',
            'maintenance_created',
            'maintenance_updated',
            'health_check_alert',
            'test_notification',
        ];

        foreach ($events as $eventType) {
            $content = buildNotificationEventContent($eventType, [
                'id' => 42,
                'title' => 'Kiểm tra hệ thống LMS',
                'severity' => 'critical',
                'status' => 'investigating',
                'services' => ['LMS (Moodle)', 'Wifi eduroam'],
                'scheduled_at' => '07/12/2026 22:00',
                'expected_end' => '07/12/2026 23:30',
                'probe_info' => 'HTTP 500 (120ms)',
                'triggered_by' => 'Admin Test',
                'message' => 'Chi tiết thông báo thử nghiệm.',
            ]);

            $this->assertStringContainsString('[UTH STATUS]', $content['subject']);
            $this->assertTrue($content['title'] !== '', "Title không được rỗng cho {$eventType}");
            $this->assertTrue($content['badge_text'] !== '', "Badge không được rỗng cho {$eventType}");
            $this->assertTrue(
                preg_match('/^#[0-9a-fA-F]{6}$/', $content['badge_color']) === 1,
                "Badge color phải là mã hex hợp lệ cho {$eventType}"
            );
            $this->assertTrue(count($content['details']) >= 3, "Details phải có đủ trường cho {$eventType}");
        }
    }

    public function testNotifyVerifiedSubscribersTargetsOnlyVerifiedSubscriptions(): void
    {
        // Cô lập dữ liệu bảng subscriptions trong phạm vi transaction rollback
        $this->pdo->exec('UPDATE subscriptions SET verified = 0');

        $ins = $this->pdo->prepare(
            'INSERT INTO subscriptions (type, endpoint, token, verified, verified_at, created_at)
             VALUES (:type, :endpoint, :token, :verified, :verified_at, NOW())'
        );

        $ins->execute([
            ':type' => 'email',
            ':endpoint' => 'verified.student@student.uth.edu.vn',
            ':token' => bin2hex(random_bytes(16)),
            ':verified' => 1,
            ':verified_at' => date('Y-m-d H:i:s'),
        ]);
        $ins->execute([
            ':type' => 'slack',
            ':endpoint' => $this->dummySlackWebhook('multi'),
            ':token' => bin2hex(random_bytes(16)),
            ':verified' => 1,
            ':verified_at' => date('Y-m-d H:i:s'),
        ]);
        $ins->execute([
            ':type' => 'email',
            ':endpoint' => 'pending.user@student.uth.edu.vn',
            ':token' => bin2hex(random_bytes(16)),
            ':verified' => 0,
            ':verified_at' => null,
        ]);

        $stats = notifyVerifiedSubscribers(
            $this->pdo,
            'incident_created',
            [
                'id' => 99,
                'title' => 'Sự cố thử nghiệm dry-run',
                'severity' => 'major',
                'status' => 'investigating',
                'services' => ['Wifi eduroam'],
                'message' => 'Đang kiểm tra gửi cảnh báo tự động.',
            ],
            ['dry_run' => true, 'site_url' => 'http://localhost/UTC-STATUS']
        );

        $this->assertSame(2, $stats['total']);
        $this->assertSame(1, $stats['email_sent']);
        $this->assertSame(1, $stats['slack_sent']);
        $this->assertSame(0, $stats['failed']);
        $this->assertSame([], $stats['errors']);
    }

    public function testNotifyVerifiedSubscribersCanTargetSingleSubscription(): void
    {
        $ins = $this->pdo->prepare(
            'INSERT INTO subscriptions (type, endpoint, token, verified, verified_at, created_at)
             VALUES (:type, :endpoint, :token, :verified, :verified_at, NOW())'
        );

        $ins->execute([
            ':type' => 'slack',
            ':endpoint' => $this->dummySlackWebhook('single'),
            ':token' => bin2hex(random_bytes(16)),
            ':verified' => 1,
            ':verified_at' => date('Y-m-d H:i:s'),
        ]);
        $targetId = (int) $this->pdo->lastInsertId();

        $ins->execute([
            ':type' => 'email',
            ':endpoint' => 'other.verified@student.uth.edu.vn',
            ':token' => bin2hex(random_bytes(16)),
            ':verified' => 1,
            ':verified_at' => date('Y-m-d H:i:s'),
        ]);

        $stats = notifyVerifiedSubscribers(
            $this->pdo,
            'test_notification',
            ['triggered_by' => 'Admin UnitTest'],
            ['subscription_id' => $targetId, 'dry_run' => true]
        );

        $this->assertSame(1, $stats['total']);
        $this->assertSame(0, $stats['email_sent']);
        $this->assertSame(1, $stats['slack_sent']);
        $this->assertSame(0, $stats['failed']);
    }

    public function testFormatNotificationSummaryHandlesEmptyAndMixedStats(): void
    {
        $this->assertSame('', formatNotificationSummary(['total' => 0, 'email_sent' => 0, 'slack_sent' => 0, 'failed' => 0]));

        $okSummary = formatNotificationSummary([
            'total' => 3,
            'email_sent' => 2,
            'slack_sent' => 1,
            'failed' => 0,
        ]);
        $this->assertStringContainsString('3 kênh', $okSummary);
        $this->assertStringContainsString('2 Email', $okSummary);
        $this->assertStringContainsString('1 Slack', $okSummary);

        $partialFailSummary = formatNotificationSummary([
            'total' => 3,
            'email_sent' => 2,
            'slack_sent' => 0,
            'failed' => 1,
        ]);
        $this->assertStringContainsString('lỗi 1/3 kênh', $partialFailSummary);
    }
}
