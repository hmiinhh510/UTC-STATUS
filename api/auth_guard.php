<?php
/**
 * UTH STATUS - API Authentication Guard
 * Bảo vệ các endpoint API nội bộ: Bắt buộc đăng nhập hệ thống
 */

declare(strict_types=1);

if (session_status() === PHP_SESSION_NONE) {
    session_start();
}

require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/maintenance_lock.php';

try {
    $guardLockState = getActiveMaintenanceLockState(Database::getInstance());
    if (!empty($guardLockState['locked']) && (($_SESSION['admin_role'] ?? '') !== 'admin')) {
        http_response_code(503);
        header('Retry-After: 1800');
        header('Content-Type: application/json; charset=utf-8');
        echo json_encode([
            'status'  => 'maintenance',
            'code'    => 503,
            'message' => 'Hệ thống đang được bảo trì. Vui lòng quay lại sau.',
        ], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT);
        exit;
    }
} catch (Throwable $e) {
    error_log('[API Guard Maintenance Check Error] ' . $e->getMessage());
}

if (!isset($_SESSION['admin_id'])) {
    http_response_code(401);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode([
        'status' => 'error',
        'code' => 401,
        'message' => 'Truy cập bị từ chối: Vui lòng đăng nhập hệ thống UTH STATUS để truy cập dữ liệu.'
    ], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT);
    exit;
}

