<?php
/**
 * UTH STATUS – Kênh Tiếp Nhận Thông Báo Tự Động Từ Bộ Phận CNTT Nhà Trường
 * File: config/it_channel.php
 *
 * Cho phép hệ thống giám sát / phòng CNTT (NOC, Zabbix, Portal CNTT, Email Relay)
 * đẩy thông báo trực tiếp qua Inbound API có xác thực X-IT-Channel-Key,
 * tương tự mô hình tiếp nhận báo cáo từ sinh viên nhưng ở chiều ngược lại (Bộ phận CNTT -> Admin & Sinh viên).
 */

declare(strict_types=1);

require_once __DIR__ . '/maintenance_lock.php';

const IT_CHANNEL_CONFIG_KEY = 'it_channel_inbound_config';

/**
 * Đảm bảo bảng `it_channel_announcements` tồn tại mà không gây implicit commit trong transaction test.
 */
function ensureItChannelAnnouncementsTable(PDO $pdo): bool
{
    static $ensured = false;
    if ($ensured) {
        return true;
    }

    try {
        $chk = $pdo->query(
            "SELECT 1 FROM information_schema.tables
             WHERE table_schema = DATABASE() AND table_name = 'it_channel_announcements' LIMIT 1"
        );
        if ($chk && $chk->fetchColumn() !== false) {
            $ensured = true;
            return true;
        }

        if ($pdo->inTransaction()) {
            return false;
        }

        $pdo->exec(
            "CREATE TABLE IF NOT EXISTS `it_channel_announcements` (
                `id`                    INT UNSIGNED NOT NULL AUTO_INCREMENT,
                `source_channel`        VARCHAR(60)  NOT NULL DEFAULT 'webhook',
                `source_name`           VARCHAR(120) NOT NULL DEFAULT 'Trung tâm CNTT UTH',
                `category`              ENUM('notice','warning','outage','maintenance','recovery') NOT NULL DEFAULT 'notice',
                `priority`              ENUM('low','normal','high','urgent') NOT NULL DEFAULT 'normal',
                `service_id`            INT UNSIGNED DEFAULT NULL,
                `title`                 VARCHAR(220) NOT NULL,
                `content`               TEXT         NOT NULL,
                `external_ref`          VARCHAR(120) DEFAULT NULL,
                `status`                ENUM('new','published','archived') NOT NULL DEFAULT 'published',
                `published_to_students` TINYINT(1)   NOT NULL DEFAULT 1,
                `created_by`            INT UNSIGNED DEFAULT NULL,
                `processed_by`          INT UNSIGNED DEFAULT NULL,
                `created_at`            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
                `updated_at`            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                PRIMARY KEY (`id`),
                UNIQUE KEY `uq_it_channel_ext_ref` (`external_ref`),
                KEY `idx_it_channel_status` (`status`, `published_to_students`, `created_at`),
                KEY `idx_it_channel_service` (`service_id`),
                CONSTRAINT `fk_it_channel_service`
                    FOREIGN KEY (`service_id`) REFERENCES `services` (`id`)
                    ON DELETE SET NULL ON UPDATE CASCADE
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
        );
        $ensured = true;
        return true;
    } catch (Throwable $e) {
        error_log('[IT Channel Schema Error] ' . $e->getMessage());
        return false;
    }
}

/**
 * Sinh hoặc đọc cấu hình Kênh tiếp nhận tin Bộ phận CNTT từ bảng `site_settings`.
 *
 * @return array{enabled:bool, auto_publish_trusted:bool, webhook_key:string}
 */
function getItChannelConfig(PDO $pdo): array
{
    $fallbackKey = hash('sha256', 'uth-status-it-channel-' . (defined('DB_NAME') ? DB_NAME : 'uth'));
    $defaults = [
        'enabled'              => true,
        'auto_publish_trusted' => true,
        'webhook_key'          => substr($fallbackKey, 0, 32),
    ];

    if (!ensureSiteSettingsTable($pdo)) {
        return $defaults;
    }

    try {
        $stmt = $pdo->prepare('SELECT setting_value FROM site_settings WHERE setting_key = :k LIMIT 1');
        $stmt->execute([':k' => IT_CHANNEL_CONFIG_KEY]);
        $raw = $stmt->fetchColumn();
        if (is_string($raw) && $raw !== '') {
            $decoded = json_decode($raw, true);
            if (is_array($decoded)) {
                return [
                    'enabled'              => isset($decoded['enabled']) ? (bool) $decoded['enabled'] : true,
                    'auto_publish_trusted' => isset($decoded['auto_publish_trusted']) ? (bool) $decoded['auto_publish_trusted'] : true,
                    'webhook_key'          => !empty($decoded['webhook_key']) ? (string) $decoded['webhook_key'] : $defaults['webhook_key'],
                ];
            }
        }

        // Khởi tạo cấu hình mặc định nếu chưa tồn tại (trừ khi đang ở giữa transaction)
        if (!$pdo->inTransaction()) {
            $defaults['webhook_key'] = bin2hex(random_bytes(16));
            saveItChannelConfig($pdo, $defaults, null);
        }
    } catch (Throwable $e) {
        error_log('[IT Channel Config Read Error] ' . $e->getMessage());
    }

    return $defaults;
}

/**
 * Lưu cấu hình kênh tiếp nhận tin Bộ phận CNTT.
 *
 * @return array{enabled:bool, auto_publish_trusted:bool, webhook_key:string}
 */
function saveItChannelConfig(PDO $pdo, array $cfg, ?int $userId = null): array
{
    ensureSiteSettingsTable($pdo);

    $clean = [
        'enabled'              => isset($cfg['enabled']) ? (bool) $cfg['enabled'] : true,
        'auto_publish_trusted' => isset($cfg['auto_publish_trusted']) ? (bool) $cfg['auto_publish_trusted'] : true,
        'webhook_key'          => trim((string) ($cfg['webhook_key'] ?? '')),
    ];
    if ($clean['webhook_key'] === '') {
        $clean['webhook_key'] = bin2hex(random_bytes(16));
    }

    $json = json_encode($clean, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    $stmt = $pdo->prepare(
        'INSERT INTO site_settings (setting_key, setting_value, updated_by, updated_at)
         VALUES (:k, :v, :ub, NOW())
         ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_by = VALUES(updated_by), updated_at = NOW()'
    );
    $stmt->execute([
        ':k'  => IT_CHANNEL_CONFIG_KEY,
        ':v'  => $json,
        ':ub' => $userId,
    ]);

    return $clean;
}

/**
 * Nhãn tiếng Việt cho loại tin, mức độ và trạng thái Kênh CNTT.
 *
 * @return array<string, string>
 */
function mapItAnnouncementMeta(array $row): array
{
    $cat = (string) ($row['category'] ?? 'notice');
    $pri = (string) ($row['priority'] ?? 'normal');
    $st  = (string) ($row['status'] ?? 'published');

    $catMap = [
        'notice'      => ['label' => 'Thông báo chung', 'badge' => 'bg-primary-subtle text-primary border border-primary-subtle', 'level' => 'info'],
        'warning'     => ['label' => 'Cảnh báo sớm',    'badge' => 'bg-warning-subtle text-warning-emphasis border border-warning-subtle', 'level' => 'warning'],
        'outage'      => ['label' => 'Sự cố từ CNTT',   'badge' => 'bg-danger-subtle text-danger border border-danger-subtle', 'level' => 'danger'],
        'maintenance' => ['label' => 'Lịch bảo trì',    'badge' => 'bg-warning-subtle text-warning-emphasis border border-warning-subtle', 'level' => 'warning'],
        'recovery'    => ['label' => 'Đã khôi phục',    'badge' => 'bg-success-subtle text-success border border-success-subtle', 'level' => 'success'],
    ];
    $priMap = [
        'low'    => ['label' => 'Thấp',        'badge' => 'bg-secondary-subtle text-secondary-emphasis'],
        'normal' => ['label' => 'Bình thường', 'badge' => 'bg-info-subtle text-info-emphasis'],
        'high'   => ['label' => 'Cao',         'badge' => 'bg-warning-subtle text-warning-emphasis'],
        'urgent' => ['label' => 'Khẩn cấp',    'badge' => 'bg-danger text-white'],
    ];
    $stMap = [
        'new'       => ['label' => 'Mới nhận (Chờ duyệt)', 'badge' => 'bg-warning text-dark'],
        'published' => ['label' => 'Đã phát hành SV',      'badge' => 'bg-success'],
        'archived'  => ['label' => 'Đã lưu trữ',           'badge' => 'bg-secondary'],
    ];

    $cm = $catMap[$cat] ?? $catMap['notice'];
    $pm = $priMap[$pri] ?? $priMap['normal'];
    $sm = $stMap[$st] ?? $stMap['published'];

    return [
        'category_label' => $cm['label'],
        'category_badge' => $cm['badge'],
        'level'          => ($pri === 'urgent' && $cat !== 'recovery') ? 'danger' : $cm['level'],
        'priority_label' => $pm['label'],
        'priority_badge' => $pm['badge'],
        'status_label'   => $sm['label'],
        'status_badge'   => $sm['badge'],
    ];
}

/**
 * Tiếp nhận một thông báo đến từ Bộ phận CNTT (hoặc nguồn giám sát ngoài) và lưu vào hệ thống.
 *
 * @return array{ok:bool, error?:string, id?:int, status?:string, published_to_students?:bool, deduplicated?:bool}
 */
function ingestItChannelAnnouncement(PDO $pdo, array $input, ?int $actorId = null, string $actorName = 'IT Channel'): array
{
    if (!ensureItChannelAnnouncementsTable($pdo)) {
        return ['ok' => false, 'error' => 'Bảng lưu trữ thông báo Bộ phận CNTT chưa sẵn sàng.'];
    }

    $title   = trim((string) ($input['title'] ?? ''));
    $content = trim((string) ($input['content'] ?? ($input['message'] ?? '')));
    if ($title === '' || $content === '') {
        return ['ok' => false, 'error' => 'Vui lòng cung cấp đầy đủ tiêu đề và nội dung thông báo từ Bộ phận CNTT.'];
    }

    $sourceChannel = substr(trim((string) ($input['source_channel'] ?? 'it_webhook')), 0, 60) ?: 'it_webhook';
    $sourceName    = substr(trim((string) ($input['source_name'] ?? 'Bộ phận CNTT UTH')), 0, 120) ?: 'Bộ phận CNTT UTH';

    $category = strtolower(trim((string) ($input['category'] ?? 'notice')));
    if (!in_array($category, ['notice', 'warning', 'outage', 'maintenance', 'recovery'], true)) {
        $category = 'notice';
    }

    $priority = strtolower(trim((string) ($input['priority'] ?? 'normal')));
    if (!in_array($priority, ['low', 'normal', 'high', 'urgent'], true)) {
        $priority = 'normal';
    }

    $serviceId = !empty($input['service_id']) ? (int) $input['service_id'] : null;
    if ($serviceId === null && !empty($input['service_name'])) {
        $svcName = trim((string) $input['service_name']);
        $sStmt = $pdo->prepare('SELECT id FROM services WHERE name = :sname LIMIT 1');
        $sStmt->execute([':sname' => $svcName]);
        $foundSid = $sStmt->fetchColumn();
        if ($foundSid) {
            $serviceId = (int) $foundSid;
        }
    } elseif ($serviceId !== null) {
        $chkSvc = $pdo->prepare('SELECT id FROM services WHERE id = :sid LIMIT 1');
        $chkSvc->execute([':sid' => $serviceId]);
        if (!$chkSvc->fetchColumn()) {
            $serviceId = null;
        }
    }

    $externalRef = trim((string) ($input['external_ref'] ?? ''));
    $externalRef = $externalRef !== '' ? substr($externalRef, 0, 120) : null;

    $cfg = getItChannelConfig($pdo);
    $autoPublish = isset($input['auto_publish'])
        ? filter_var($input['auto_publish'], FILTER_VALIDATE_BOOLEAN)
        : (bool) $cfg['auto_publish_trusted'];

    $status = $autoPublish ? 'published' : 'new';
    $publishedFlag = $autoPublish ? 1 : 0;

    if ($externalRef !== null) {
        $dupStmt = $pdo->prepare('SELECT id FROM it_channel_announcements WHERE external_ref = :eref LIMIT 1');
        $dupStmt->execute([':eref' => $externalRef]);
        $existingId = (int) $dupStmt->fetchColumn();
        if ($existingId > 0) {
            $up = $pdo->prepare(
                'UPDATE it_channel_announcements
                 SET source_channel = :sc, source_name = :sn, category = :cat, priority = :pri,
                     service_id = :sid, title = :title, content = :content,
                     status = :st, published_to_students = :pub, updated_at = NOW()
                 WHERE id = :id'
            );
            $up->execute([
                ':sc'      => $sourceChannel,
                ':sn'      => $sourceName,
                ':cat'     => $category,
                ':pri'     => $priority,
                ':sid'     => $serviceId,
                ':title'   => substr($title, 0, 220),
                ':content' => $content,
                ':st'      => $status,
                ':pub'     => $publishedFlag,
                ':id'      => $existingId,
            ]);
            return [
                'ok'                    => true,
                'id'                    => $existingId,
                'status'                => $status,
                'published_to_students' => $publishedFlag === 1,
                'deduplicated'          => true,
            ];
        }
    }

    $ins = $pdo->prepare(
        'INSERT INTO it_channel_announcements
         (source_channel, source_name, category, priority, service_id, title, content, external_ref, status, published_to_students, created_by, processed_by, created_at, updated_at)
         VALUES (:sc, :sn, :cat, :pri, :sid, :title, :content, :eref, :st, :pub, :cby, :pby, NOW(), NOW())'
    );
    $ins->execute([
        ':sc'      => $sourceChannel,
        ':sn'      => $sourceName,
        ':cat'     => $category,
        ':pri'     => $priority,
        ':sid'     => $serviceId,
        ':title'   => substr($title, 0, 220),
        ':content' => $content,
        ':eref'    => $externalRef,
        ':st'      => $status,
        ':pub'     => $publishedFlag,
        ':cby'     => $actorId,
        ':pby'     => $autoPublish ? $actorId : null,
    ]);
    $newId = (int) $pdo->lastInsertId();

    try {
        $ip = $_SERVER['REMOTE_ADDR'] ?? '127.0.0.1';
        $log = $pdo->prepare(
            'INSERT INTO activity_logs (user_id, username, action, target_type, target_id, details, ip_address, created_at)
             VALUES (:uid, :uname, "it_channel_inbound", "it_channel", :tid, :details, :ip, NOW())'
        );
        $log->execute([
            ':uid'     => $actorId,
            ':uname'   => substr($actorName !== '' ? $actorName : $sourceName, 0, 80),
            ':tid'     => $newId,
            ':details' => "Nhận thông báo CNTT [#{$newId}] từ {$sourceName} ({$sourceChannel}): {$title}",
            ':ip'      => substr((string) $ip, 0, 45),
        ]);
    } catch (Throwable $e) {
        error_log('[IT Channel Audit Error] ' . $e->getMessage());
    }

    return [
        'ok'                    => true,
        'id'                    => $newId,
        'status'                => $status,
        'published_to_students' => $publishedFlag === 1,
        'deduplicated'          => false,
    ];
}
