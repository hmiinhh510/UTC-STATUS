<?php
/**
 * UTH STATUS – Quản Lý Ảnh Chụp Màn Hình Đính Kèm Báo Cáo Sự Cố
 * File: config/incident_media.php
 */

declare(strict_types=1);

const INCIDENT_SCREENSHOT_MAX_BYTES = 3145728; // 3 MB

/**
 * Đảm bảo bảng `incident_reports` có cột `screenshot_data` mà không gây implicit commit trong transaction.
 */
function ensureIncidentReportScreenshotColumn(PDO $pdo): bool
{
    static $ensured = false;
    if ($ensured) {
        return true;
    }

    try {
        $chk = $pdo->query(
            "SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'incident_reports' AND column_name = 'screenshot_data' LIMIT 1"
        );
        if ($chk && $chk->fetchColumn() !== false) {
            $ensured = true;
            return true;
        }

        if ($pdo->inTransaction()) {
            return false;
        }

        $pdo->exec(
            "ALTER TABLE `incident_reports`
             ADD COLUMN `screenshot_data` MEDIUMTEXT DEFAULT NULL COMMENT 'Ảnh chụp màn hình lỗi (Data URI)' AFTER `description`"
        );
        $ensured = true;
        return true;
    } catch (Throwable $e) {
        error_log('[Incident Screenshot Schema Error] ' . $e->getMessage());
        return false;
    }
}

/**
 * Kiểm tra và làm sạch ảnh chụp màn hình dạng Data URI base64 (PNG/JPEG/WEBP/GIF).
 */
function sanitizeIncidentScreenshotData(?string $raw): ?string
{
    if ($raw === null) {
        return null;
    }

    $trimmed = trim($raw);
    if ($trimmed === '') {
        return null;
    }

    if (!preg_match('#^data:image/(png|jpeg|jpg|webp|gif);base64,([A-Za-z0-9+/=]+)$#i', $trimmed, $m)) {
        return null;
    }

    $mimeType = strtolower($m[1]) === 'jpg' ? 'jpeg' : strtolower($m[1]);
    $decoded = base64_decode($m[2], true);
    if ($decoded === false || $decoded === '' || strlen($decoded) > INCIDENT_SCREENSHOT_MAX_BYTES) {
        return null;
    }

    return 'data:image/' . $mimeType . ';base64,' . base64_encode($decoded);
}
