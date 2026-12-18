<?php
declare(strict_types=1);

namespace Tests\Feature;

use Tests\TestCase;

class MaintenanceLockTest extends TestCase {
    protected bool $useTransaction = false;

    public function setUp(): void {
        parent::setUp();
        require_once __DIR__ . '/../../config/maintenance_lock.php';
        ensureSiteSettingsTable($this->pdo);
    }

    private function captureSiteLockRow(): mixed {
        $stmt = $this->pdo->prepare('SELECT setting_value, updated_by FROM site_settings WHERE setting_key = :k LIMIT 1');
        $stmt->execute([':k' => SITE_MAINTENANCE_LOCK_KEY]);
        return $stmt->fetch();
    }

    private function restoreSiteLockRow(mixed $prevRow): void {
        if (is_array($prevRow)) {
            $restore = $this->pdo->prepare(
                'INSERT INTO site_settings (setting_key, setting_value, updated_by, updated_at)
                 VALUES (:k, :v, :ub, NOW())
                 ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_by = VALUES(updated_by), updated_at = NOW()'
            );
            $restore->execute([
                ':k'  => SITE_MAINTENANCE_LOCK_KEY,
                ':v'  => $prevRow['setting_value'],
                ':ub' => $prevRow['updated_by'],
            ]);
            return;
        }
        $this->pdo->prepare('DELETE FROM site_settings WHERE setting_key = :k')->execute([':k' => SITE_MAINTENANCE_LOCK_KEY]);
    }

    public function testMaintenanceLockBlocksVisitorsAndStudentsWhileAllowingAdminAndHealthcheck(): void {
        $prevRow = $this->captureSiteLockRow();

        try {
            // Đảm bảo mặc định đang mở
            saveMaintenanceLockSettings($this->pdo, [
                'manual_lock'              => false,
                'auto_lock_on_in_progress' => false,
                'maintenance_id'           => null,
                'custom_message'           => '',
            ], 1);

            $unlockedIndex = $this->callEndpoint('index.php');
            $this->assertFalse(
                str_contains($unlockedIndex['stdout'], 'ĐANG BẢO TRÌ HỆ THỐNG'),
                'Khi chưa bật khóa bảo trì, index.php không được hiển thị trang bảo trì.'
            );

            // Bật khóa thủ công ngay lập tức
            saveMaintenanceLockSettings($this->pdo, [
                'manual_lock'              => true,
                'auto_lock_on_in_progress' => false,
                'maintenance_id'           => 1,
                'custom_message'           => 'Đang nâng cấp máy chủ CSDL lúc 22:30.',
            ], 1);

            // 1. Khách vãng lai vào index.php -> trang bảo trì (và không lộ link Đăng nhập Quản trị viên)
            $guestIndex = $this->callEndpoint('index.php');
            $this->assertStringContainsString('Trang web hiện đang tạm khóa để bảo trì hệ thống', $guestIndex['stdout']);
            $this->assertStringContainsString('Đang nâng cấp máy chủ CSDL lúc 22:30.', $guestIndex['stdout']);
            $this->assertFalse(str_contains($guestIndex['stdout'], 'Đăng nhập Quản trị viên'));

            // 2. Sinh viên đã có session vào index.php -> trang bảo trì
            $studentSession = ['admin_id' => 3, 'admin_name' => 'Sinh Viên Test', 'admin_role' => 'student'];
            $studentIndex = $this->callEndpoint('index.php', [], [], $studentSession);
            $this->assertStringContainsString('ĐANG BẢO TRÌ HỆ THỐNG', $studentIndex['stdout']);
            $this->assertFalse(str_contains($studentIndex['stdout'], 'Đăng nhập Quản trị viên'));

            // 3. Truy cập admin/login.php không có ?admin_access=1 -> trang bảo trì
            $loginPage = $this->callEndpoint('admin/login.php');
            $this->assertStringContainsString('ĐANG BẢO TRÌ HỆ THỐNG', $loginPage['stdout']);
            $this->assertFalse(str_contains($loginPage['stdout'], 'Đăng nhập Quản trị viên'));

            // 4. Các API JSON và trang verify/unsubscribe bị chặn khi khóa bảo trì
            $studentApi = $this->callEndpoint('api/status.php', [], [], $studentSession);
            $apiJson = json_decode($studentApi['stdout'], true);
            $this->assertTrue(is_array($apiJson));
            $this->assertSame('maintenance', $apiJson['status'] ?? null);
            $this->assertSame(503, $apiJson['code'] ?? null);

            foreach (['api/ai_chat.php', 'api/incident_queue.php'] as $lockedApi) {
                $lockedRes = $this->callEndpoint($lockedApi, [], [], $studentSession);
                $lockedJson = json_decode($lockedRes['stdout'], true);
                $this->assertTrue(is_array($lockedJson), "API {$lockedApi} phải trả JSON khi khóa bảo trì.");
                $this->assertSame('maintenance', $lockedJson['status'] ?? null);
                $this->assertSame(503, $lockedJson['code'] ?? null);
            }

            foreach (['verify.php', 'unsubscribe.php'] as $lockedPage) {
                $pageRes = $this->callEndpoint($lockedPage, ['token' => 'test'], [], $studentSession);
                $this->assertStringContainsString('ĐANG BẢO TRÌ HỆ THỐNG', $pageRes['stdout']);
            }

            // 5. Thử đăng nhập sinh viên tại ?admin_access=1 -> bị từ chối do đang bảo trì
            $csrf = bin2hex(random_bytes(32));
            $this->callEndpoint(
                'admin/login.php',
                ['admin_access' => '1'],
                [
                    'csrf_token'   => $csrf,
                    'action'       => 'login',
                    'admin_access' => '1',
                    'account'      => 'sinhvien',
                    'password'     => 'SinhVien@123',
                ],
                ['csrf_token' => $csrf],
                'POST'
            );
            $blockedAudit = $this->pdo->prepare(
                "SELECT COUNT(*) FROM activity_logs WHERE username = 'sinhvien' AND action = 'login_blocked_maintenance'"
            );
            $blockedAudit->execute();
            $this->assertGreaterThanOrEqual(1, (int) $blockedAudit->fetchColumn());

            // 6. Admin truy cập admin/login.php?admin_access=1, admin/index.php, index.php và health.php vẫn bình thường
            $adminLoginPage = $this->callEndpoint('admin/login.php', ['admin_access' => '1']);
            $this->assertStringContainsString('Chỉ Quản trị viên được phép đăng nhập', $adminLoginPage['stdout']);

            $adminSession = ['admin_id' => 1, 'admin_name' => 'Admin User', 'admin_role' => 'admin'];
            $adminDash = $this->callEndpoint('admin/index.php', [], [], $adminSession);
            $this->assertStringContainsString('Khóa Đường Link Web Khi Bảo Trì', $adminDash['stdout']);

            $adminHome = $this->callEndpoint('index.php', [], [], $adminSession);
            $this->assertStringContainsString('Chế độ khóa bảo trì đang bật', $adminHome['stdout']);

            $healthRes = $this->callEndpoint('health.php');
            $healthJson = json_decode($healthRes['stdout'], true);
            $this->assertSame('ok', $healthJson['status'] ?? null);
        } finally {
            $this->pdo->prepare("DELETE FROM activity_logs WHERE username = 'sinhvien' AND action = 'login_blocked_maintenance'")->execute();
            $this->restoreSiteLockRow($prevRow);
        }
    }

    public function testAutoLockActivatesWhenInProgressMaintenanceExists(): void {
        $prevRow = $this->captureSiteLockRow();

        $this->pdo->prepare(
            "INSERT INTO maintenances (title, description, status, scheduled_at, expected_end, created_by, created_at, updated_at)
             VALUES ('Auto Lock Test Maint', 'Kiểm tra tự động khóa web khi đang bảo trì', 'in_progress', NOW(), DATE_ADD(NOW(), INTERVAL 2 HOUR), 1, NOW(), NOW())"
        )->execute();
        $maintId = (int) $this->pdo->lastInsertId();

        try {
            saveMaintenanceLockSettings($this->pdo, [
                'manual_lock'              => false,
                'auto_lock_on_in_progress' => true,
                'maintenance_id'           => $maintId,
                'custom_message'           => '',
            ], 1);

            $state = getActiveMaintenanceLockState($this->pdo);
            $this->assertTrue($state['locked']);
            $this->assertSame('auto_maintenance', $state['reason']);

            // Mở khóa qua hành động Admin (tắt cả manual và auto lock)
            $csrf = bin2hex(random_bytes(32));
            $this->callEndpoint(
                'admin/index.php',
                [],
                [
                    'csrf_token' => $csrf,
                    'action'     => 'update_maintenance_lock',
                    'lock_mode'  => 'unlock_now',
                ],
                [
                    'admin_id'   => 1,
                    'admin_name' => 'Admin User',
                    'admin_role' => 'admin',
                    'csrf_token' => $csrf,
                ],
                'POST'
            );

            $afterUnlock = getActiveMaintenanceLockState($this->pdo);
            $this->assertFalse($afterUnlock['locked']);
        } finally {
            $this->pdo->prepare("DELETE FROM activity_logs WHERE action = 'update_maintenance_lock' AND details LIKE '%sau bảo trì%'")->execute();
            $this->pdo->prepare('DELETE FROM maintenances WHERE id = :id')->execute([':id' => $maintId]);
            $this->restoreSiteLockRow($prevRow);
        }
    }
}
