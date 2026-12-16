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
require_once __DIR__ . '/../config/mobile_auth.php';

try {
    $guardPdo = Database::getInstance();
    authenticateBearerToken($guardPdo);
    enforceApiMaintenanceLock($guardPdo);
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

