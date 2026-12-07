<?php
declare(strict_types=1);

namespace Tests\Feature;

use Tests\TestCase;

class FifoIncidentQueueTest extends TestCase {
    protected bool $useTransaction = false;

    public function testStudentCanSubmitIncidentReport(): void {
        $studentSession = [
            'admin_id'   => 8,
            'admin_name' => 'Nguyễn Minh Ngọc',
            'admin_role' => 'student'
        ];

        // 1. Dữ liệu thiếu trường bắt buộc
        $resInvalid = $this->callEndpoint('api/report_incident.php', [], [
            'reporter_name' => '',
            'title'         => 'Test thiếu trường'
        ], $studentSession, 'POST');

        $this->assertTrue($resInvalid['is_json']);
        $this->assertSame(422, $resInvalid['http_code']);
        $this->assertFalse($resInvalid['json']['success'] ?? true);
        $this->assertStringContainsString('Vui lòng điền đầy đủ', $resInvalid['json']['error'] ?? '');

        // 2. Dữ liệu hợp lệ
        $validData = [
            'reporter_name'  => 'Nguyễn Minh Ngọc',
            'student_code'   => 'SV20261109',
            'reporter_email' => 'ngoc.test@student.utc.edu.vn',
            'location'       => 'Phòng máy C3-201',
            'title'          => 'Lỗi không đăng nhập được mạng Wi-Fi eduroam tầng 2',
            'description'    => 'Sinh viên nhập đúng tài khoản nhưng trang đăng nhập báo timeout.',
            'service_id'     => 6, // Wifi eduroam
            'severity'       => 'high'
        ];

        $resValid = $this->callEndpoint('api/report_incident.php', [], $validData, $studentSession, 'POST');
        $this->assertTrue($resValid['is_json']);
        $this->assertSame(201, $resValid['http_code']);
        $this->assertTrue($resValid['json']['success'] ?? false);
        $this->assertGreaterThanOrEqual(1, (int)($resValid['json']['report_id'] ?? 0));
        $this->assertSame('pending', $resValid['json']['status'] ?? null);
    }

    public function testReportFieldLengthLimits(): void {
        $session = ['admin_id' => 8, 'admin_role' => 'student'];
        $prefix = 'limit-' . bin2hex(random_bytes(5));
        $atLimit = [
            'reporter_name'  => str_repeat('ễ', 100),
            'student_code'   => str_repeat('📚', 50),
            'reporter_email' => str_repeat('a', 54) . '@' . str_repeat('b', 60) . '.' . str_repeat('c', 29) . '.test',
            'location'       => str_repeat('Đ', 150),
            'title'          => $prefix . str_repeat('📚', 255 - strlen($prefix)),
            'description'    => str_repeat('📚', 16383) . 'abc', // 65,535 UTF-8 bytes
        ];

        $fetchReports = $this->pdo->prepare(
            'SELECT reporter_name, student_code, reporter_email, location, title, description
             FROM incident_reports WHERE title LIKE ?'
        );
        $titlePattern = $prefix . '%';

        try {
            $accepted = $this->callEndpoint('api/report_incident.php', [], $atLimit, $session, 'POST');
            $this->assertSame(201, $accepted['http_code']);
            $fetchReports->execute([$titlePattern]);
            $this->assertTrue($fetchReports->fetchAll() === [$atLimit], 'Báo cáo ở đúng giới hạn phải được lưu đầy đủ.');

            $audit = $this->pdo->prepare(
                "SELECT username FROM activity_logs WHERE action = 'user_incident_report' AND target_type = 'incident_report' AND target_id = ?"
            );
            $audit->execute([$accepted['json']['report_id']]);
            $this->assertSame(str_repeat('ễ', 79) . '…', $audit->fetchColumn());

            foreach ($atLimit as $field => $value) {
                $overLimit = $atLimit;
                $overLimit[$field] = $value . 'x';
                $rejected = $this->callEndpoint('api/report_incident.php', [], $overLimit, $session, 'POST');

                $this->assertSame(422, $rejected['http_code'], $field);
                $this->assertSame(false, $rejected['json']['success'] ?? null, $field);
                $this->assertSame($field, $rejected['json']['field'] ?? null);
                $fetchReports->execute([$titlePattern]);
                $this->assertTrue($fetchReports->fetchAll() === [$atLimit], "Dữ liệu vượt giới hạn của {$field} phải bị từ chối trước khi ghi.");
            }
        } finally {
            $this->pdo->prepare(
                "DELETE FROM activity_logs WHERE action = 'user_incident_report' AND target_type = 'incident_report'
                 AND target_id IN (SELECT id FROM incident_reports WHERE title LIKE ?)"
            )->execute([$titlePattern]);
            $this->pdo->prepare('DELETE FROM incident_reports WHERE title LIKE ?')->execute([$titlePattern]);
        }
    }

    public function testAnonymousVisitorCannotReadQueue(): void {
        $res = $this->callEndpoint('api/incident_queue.php');
        $this->assertSame(401, $res['http_code']);
        $this->assertTrue($res['is_json']);
        $this->assertFalse(isset($res['json']['incidents']));
    }

    public function testStudentCannotReadQueue(): void {
        $session = ['admin_id' => 3, 'admin_role' => 'student'];
        $res = $this->callEndpoint('api/incident_queue.php', [], [], $session);
        $this->assertSame(403, $res['http_code']);
        $this->assertSame(false, $res['json']['success']);
        $this->assertFalse(isset($res['json']['incidents']));
    }

    public function testFormerStaffMemberCannotReadQueueWithAnOldSession(): void {
        $session = ['admin_id' => 3, 'admin_role' => 'editor'];
        $res = $this->callEndpoint('api/incident_queue.php', [], [], $session);
        $this->assertSame(403, $res['http_code']);
        $this->assertFalse(isset($res['json']['incidents']));

        $page = $this->callEndpoint('admin/index.php', [], [], $session);
        $this->assertSame(302, $page['http_code']);
        $this->assertSame('', $page['stdout']);
    }

    public function testEditorCanReadQueue(): void {
        $session = ['admin_id' => 2, 'admin_role' => 'editor'];
        $res = $this->callEndpoint('api/incident_queue.php', [], [], $session);
        $this->assertSame(200, $res['http_code']);
        $this->assertSame(true, $res['json']['success']);
        $this->assertArrayHasKey('incidents', $res['json']);
    }

    public function testFifoQueueOrderingAndPriorityRanking(): void {
        $adminSession = [
            'admin_id'   => 1,
            'admin_role' => 'admin',
            'admin_name' => 'Admin'
        ];

        $res = $this->callEndpoint('api/incident_queue.php', [], [], $adminSession, 'GET');
        $this->assertTrue($res['is_json']);
        $this->assertSame(200, $res['http_code']);
        $json = $res['json'];

        $this->assertTrue($json['success'] ?? false);
        $this->assertArrayHasKey('summary', $json);
        $this->assertArrayHasKey('incidents', $json);

        // Kiểm tra cơ chế FIFO: Nếu có nhiều báo cáo chưa xử lý, báo cáo gửi trước xếp trên
        $items = $json['incidents'];
        $unresolvedItems = array_values(array_filter($items, fn($it) => $it['status'] !== 'resolved' && $it['status'] !== 'rejected'));

        if (count($unresolvedItems) >= 2) {
            $firstTime = strtotime($unresolvedItems[0]['created_at']);
            $secondTime = strtotime($unresolvedItems[1]['created_at']);

            $this->assertLessThanOrEqual(
                $secondTime,
                $firstTime,
                'Cơ chế FIFO: Báo cáo gửi trước (created_at sớm hơn) phải xếp trên (#1 < #2)'
            );

            $this->assertEquals('#1', $unresolvedItems[0]['fifo_rank']);
            $this->assertEquals('#2', $unresolvedItems[1]['fifo_rank']);
        }
    }

    public function testAdminCanUpdateFifoIncidentStatus(): void {
        $adminSession = [
            'admin_id'   => 1,
            'admin_role' => 'admin',
            'admin_name' => 'Admin'
        ];

        // Lấy 1 report ID bất kỳ
        $listRes = $this->callEndpoint('api/incident_queue.php', [], [], $adminSession, 'GET');
        $this->assertTrue($listRes['is_json']);
        $items = $listRes['json']['incidents'] ?? [];

        if (!empty($items)) {
            $targetReportId = $items[0]['id'];

            // Cập nhật trạng thái
            $updateRes = $this->callEndpoint('api/incident_queue.php', [], [
                'report_id'  => $targetReportId,
                'status'     => 'resolved',
                'admin_note' => 'Kiểm thử giải quyết sự cố FIFO tự động.'
            ], $adminSession, 'POST');

            $this->assertTrue($updateRes['is_json']);
            $this->assertTrue($updateRes['json']['success'] ?? false);
        }
    }
}
