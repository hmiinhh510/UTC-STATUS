<?php
declare(strict_types=1);

namespace Tests\Unit;

use Tests\TestCase;

class MaintenanceLockUnitTest extends TestCase {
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

    public function testSaveSettingsNormalizesFieldsAndClampsCustomMessage(): void {
        $prevRow = $this->captureSiteLockRow();

        try {
            $longMessage = '  ' . str_repeat('Bảo trì ', 90) . '  ';
            saveMaintenanceLockSettings($this->pdo, [
                'manual_lock'              => false,
                'auto_lock_on_in_progress' => false,
                'maintenance_id'           => 0,
                'custom_message'           => $longMessage,
            ], 1);

            $saved = getMaintenanceLockSettings($this->pdo);
            $this->assertFalse($saved['manual_lock']);
            $this->assertFalse($saved['auto_lock_on_in_progress']);
            $this->assertNull($saved['maintenance_id']);
            $this->assertSame(500, mb_strlen($saved['custom_message']));
            $this->assertFalse(str_starts_with($saved['custom_message'], ' '));

            $defaults = defaultMaintenanceLockSettings();
            $this->assertFalse($defaults['manual_lock']);
            $this->assertSame('', $defaults['custom_message']);
        } finally {
            $this->restoreSiteLockRow($prevRow);
        }
    }

    public function testGetActiveLockStateProvidesFallbackMessageWhenCustomMessageEmpty(): void {
        $prevRow = $this->captureSiteLockRow();

        try {
            saveMaintenanceLockSettings($this->pdo, [
                'manual_lock'              => true,
                'auto_lock_on_in_progress' => false,
                'maintenance_id'           => -5,
                'custom_message'           => '',
            ], 1);

            $state = getActiveMaintenanceLockState($this->pdo);
            $this->assertTrue($state['locked']);
            $this->assertSame('manual', $state['reason']);
            $this->assertTrue(trim($state['message']) !== '');
        } finally {
            $this->restoreSiteLockRow($prevRow);
        }
    }
}
