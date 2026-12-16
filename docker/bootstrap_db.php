<?php
/**
 * UTH STATUS — CLI Database Bootstrapper cho Docker / Railway.
 *
 * Chờ MySQL sẵn sàng, import schema.sql nếu database còn trống, đảm bảo bảng
 * `auth_otps` tồn tại, và chạy seed_uth.php khi khởi tạo lần đầu.
 */

declare(strict_types=1);

if (PHP_SAPI !== 'cli') {
    http_response_code(404);
    exit;
}

require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/maintenance_lock.php';
require_once __DIR__ . '/../config/account_expiry.php';
require_once __DIR__ . '/../config/incident_media.php';

/**
 * Kết nối MySQL qua mysqli để chạy nhiều câu lệnh DDL/DML từ tệp .sql.
 */
function openBootstrapMysqli(): mysqli
{
    mysqli_report(MYSQLI_REPORT_ERROR | MYSQLI_REPORT_STRICT);
    $mysqli = mysqli_init();
    if (!$mysqli) {
        throw new RuntimeException('Không thể khởi tạo mysqli.');
    }

    $flags = 0;
    if (DB_SSL_ENABLED) {
        if (DB_SSL_CA !== '' && is_file(DB_SSL_CA)) {
            $mysqli->ssl_set(null, null, DB_SSL_CA, null, null);
        }
        $flags = MYSQLI_CLIENT_SSL;
    }

    $mysqli->real_connect(DB_HOST, DB_USER, DB_PASS, DB_NAME, (int) DB_PORT, null, $flags);
    $mysqli->set_charset('utf8mb4');
    return $mysqli;
}

/**
 * Chạy tệp SQL vào DB hiện tại (loại bỏ CREATE DATABASE / USE để tương thích DB trên cloud).
 */
function executeSqlFileIntoCurrentDb(string $sqlPath): void
{
    if (!is_file($sqlPath)) {
        throw new RuntimeException("Không tìm thấy file SQL: {$sqlPath}");
    }

    $sql = file_get_contents($sqlPath);
    if ($sql === false || trim($sql) === '') {
        return;
    }

    // Gỡ câu lệnh tạo/chọn database mặc định `status_page_db` khi deploy với tên DB cloud
    $sql = preg_replace('/^\s*CREATE\s+DATABASE\b[^;]*;/ims', '', $sql) ?? $sql;
    $sql = preg_replace('/^\s*USE\s+`?status_page_db`?\s*;/ims', '', $sql) ?? $sql;
    $sql = "SET NAMES utf8mb4;\n" . $sql;

    $mysqli = openBootstrapMysqli();
    try {
        $mysqli->multi_query($sql);
        do {
            if ($res = $mysqli->store_result()) {
                $res->free();
            }
        } while ($mysqli->more_results() && $mysqli->next_result());
    } finally {
        $mysqli->close();
    }
}

echo "[Bootstrap DB] Đang kết nối MySQL " . DB_HOST . ":" . DB_PORT . " / " . DB_NAME . "...\n";

$pdo = null;
$maxWaitSeconds = 45;
$deadline = time() + $maxWaitSeconds;

while (time() <= $deadline) {
    try {
        $pdo = Database::getInstance();
        $pdo->query('SELECT 1');
        break;
    } catch (Throwable $e) {
        $pdo = null;
        if (time() + 2 > $deadline) {
            fwrite(STDERR, "[Bootstrap DB] Hết thời gian chờ MySQL: {$e->getMessage()}\n");
            exit(1);
        }
        sleep(2);
    }
}

if (!$pdo) {
    exit(1);
}

$hasUsers = (bool) $pdo->query("SHOW TABLES LIKE 'users'")->fetchColumn();
if (!$hasUsers) {
    echo "[Bootstrap DB] Database trống -> đang import database/schema.sql...\n";
    executeSqlFileIntoCurrentDb(__DIR__ . '/../database/schema.sql');
}

$hasAuthOtps = (bool) $pdo->query("SHOW TABLES LIKE 'auth_otps'")->fetchColumn();
if (!$hasAuthOtps) {
    echo "[Bootstrap DB] Đang chạy database/auth_otp_migration.sql...\n";
    executeSqlFileIntoCurrentDb(__DIR__ . '/../database/auth_otp_migration.sql');
}

ensureSiteSettingsTable($pdo);
ensureUsersExpiryColumn($pdo);
ensureIncidentReportScreenshotColumn($pdo);

$serviceCount = (int) $pdo->query('SELECT COUNT(*) FROM services')->fetchColumn();
$uptimeCount  = (int) $pdo->query('SELECT COUNT(*) FROM service_daily_uptime')->fetchColumn();
if ($serviceCount === 0 || $uptimeCount === 0) {
    echo "[Bootstrap DB] Đang chạy database/seed_uth.php để tạo dữ liệu mẫu UTH...\n";
    require __DIR__ . '/../database/seed_uth.php';
}

echo "[Bootstrap DB] Sẵn sàng.\n";
