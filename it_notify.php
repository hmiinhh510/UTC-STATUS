<?php
/**
 * UTH STATUS – Cổng Gửi Thông Báo Từ Phòng Ban IT Nhà Trường Tới Admin
 * File: it_notify.php
 *
 * Trang dành cho Phòng ban IT (Đội mạng, Hệ thống, Vận hành) gửi nhanh thông báo
 * Sự cố, Kế hoạch Bảo trì hoặc Xác nhận Hoàn thành / Khôi phục về cho Admin UTH STATUS xử lý.
 */

declare(strict_types=1);
session_start();
header('Content-Type: text/html; charset=UTF-8');

require_once __DIR__ . '/config/database.php';
require_once __DIR__ . '/config/it_channel.php';

$pdo = Database::getInstance();
$pdo->exec('SET NAMES utf8mb4');
ensureItChannelAnnouncementsTable($pdo);
$cfg = getItChannelConfig($pdo);

if (empty($_SESSION['it_notify_csrf'])) {
    $_SESSION['it_notify_csrf'] = bin2hex(random_bytes(32));
}
$csrf = $_SESSION['it_notify_csrf'];

$services = [];
try {
    $services = $pdo->query('SELECT id, name FROM services ORDER BY sort_order ASC, id ASC')->fetchAll(PDO::FETCH_ASSOC);
} catch (Throwable $e) {
    $services = [];
}

$prefillKey = trim((string) ($_GET['key'] ?? ''));
$feedback = null;

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'POST') {
    if (!hash_equals($csrf, (string) ($_POST['csrf_token'] ?? ''))) {
        $feedback = ['type' => 'danger', 'message' => 'Phiên làm việc hết hạn. Vui lòng tải lại trang và gửi lại.'];
    } elseif (empty($cfg['enabled'])) {
        $feedback = ['type' => 'warning', 'message' => 'Kênh tiếp nhận tin từ Phòng ban IT đang tạm tắt trong cấu hình Admin.'];
    } else {
        $providedKey = trim((string) ($_POST['channel_key'] ?? ''));
        $isAdminSession = !empty($_SESSION['admin_id']) && (($_SESSION['admin_role'] ?? '') === 'admin');
        if (!$isAdminSession && ($providedKey === '' || !hash_equals((string) $cfg['webhook_key'], $providedKey))) {
            $feedback = ['type' => 'danger', 'message' => 'Mã xác thực Kênh IT (X-IT-Channel-Key) không chính xác.'];
            $prefillKey = $providedKey;
        } else {
            $prefillKey = $providedKey !== '' ? $providedKey : $prefillKey;
            $res = ingestItChannelAnnouncement($pdo, [
                'source_channel' => 'it_department_portal',
                'source_name'    => trim((string) ($_POST['source_name'] ?? 'Phòng ban IT UTH')),
                'category'       => trim((string) ($_POST['category'] ?? 'outage')),
                'priority'       => trim((string) ($_POST['priority'] ?? 'high')),
                'service_id'     => !empty($_POST['service_id']) ? (int) $_POST['service_id'] : null,
                'title'          => trim((string) ($_POST['title'] ?? '')),
                'content'        => trim((string) ($_POST['content'] ?? '')),
                'scheduled_at'   => $_POST['scheduled_at'] ?? null,
                'expected_end'   => $_POST['expected_end'] ?? null,
                'auto_publish'   => false, // Luôn chuyển vào hộp thư Admin để Admin Công bố / Lên lịch / Khôi phục
            ], null, trim((string) ($_POST['source_name'] ?? 'Phòng ban IT UTH')));

            if ($res['ok']) {
                $feedback = [
                    'type'    => 'success',
                    'message' => "Đã gửi thông báo mã [#{$res['id']}] tới Trang Quản trị (Admin UTH STATUS) thành công! Admin sẽ xem và cập nhật trạng thái hệ thống ngay.",
                ];
            } else {
                $feedback = ['type' => 'danger', 'message' => $res['error'] ?? 'Không thể gửi thông báo.'];
            }
        }
    }
}
?>
<!DOCTYPE html>
<html lang="vi">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Cổng Gửi Thông Báo Phòng Ban IT – UTH STATUS</title>
  <link rel="icon" type="image/x-icon" href="favicon.ico" />
  <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" />
  <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.5.2/css/all.min.css" />
  <style>
    :root { --uth-teal: #0F6E66; --uth-teal-dark: #0b5750; }
    body {
      min-height: 100vh;
      background: linear-gradient(145deg, #f0f9f8 0%, #f8fafc 60%, #eef2ff 100%);
      font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
    }
    .it-shell { max-width: 780px; margin: 0 auto; padding: 28px 16px 48px; }
    .it-card {
      background: #ffffff;
      border-radius: 20px;
      border: 1px solid rgba(15, 110, 102, 0.14);
      box-shadow: 0 12px 32px rgba(15, 23, 42, 0.06);
      padding: 26px;
    }
    .btn-uth { background: var(--uth-teal); color: #fff; border: 0; font-weight: 700; }
    .btn-uth:hover { background: var(--uth-teal-dark); color: #fff; }
  </style>
</head>
<body>
  <div class="it-shell">
    <div class="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-3">
      <div class="d-flex align-items-center gap-2">
        <img src="assets/img/icons/icon-192.png" alt="UTH" width="38" height="38" class="rounded-3 border" />
        <div>
          <div class="fw-bold" style="color:var(--uth-teal)">CỔNG BÁO TIN PHÒNG BAN IT</div>
          <div class="small text-muted">Gửi thông báo Sự cố / Bảo trì / Hoàn thành về Admin UTH STATUS</div>
        </div>
      </div>
      <a href="admin/index.php#tab-it-channel" class="btn btn-sm btn-outline-secondary rounded-pill px-3 fw-semibold">
        <i class="fa-solid fa-gauge-high me-1"></i>Trang Admin
      </a>
    </div>

    <div class="it-card">
      <h1 class="h5 fw-bold mb-1">Gửi Thông Báo Vận Hành Từ Phòng Ban IT Về Admin</h1>
      <p class="small text-muted mb-3">
        Khi phát hiện sự cố, chuẩn bị bảo trì hoặc đã khắc phục xong dịch vụ, bộ phận IT gửi thông báo tại đây để Quản trị viên công bố hoặc khôi phục trạng thái hệ thống về bình thường.
      </p>

      <?php if ($feedback): ?>
        <div class="alert alert-<?= htmlspecialchars($feedback['type']) ?> small fw-semibold">
          <?= htmlspecialchars($feedback['message']) ?>
        </div>
      <?php endif; ?>

      <form method="POST" action="it_notify.php<?= $prefillKey !== '' ? '?key=' . urlencode($prefillKey) : '' ?>">
        <input type="hidden" name="csrf_token" value="<?= htmlspecialchars($csrf) ?>" />

        <div class="row g-3 mb-3">
          <div class="col-md-6">
            <label for="itSourceName" class="form-label small fw-bold">Đơn vị / Phòng ban IT gửi <span class="text-danger">*</span></label>
            <input type="text" id="itSourceName" name="source_name" class="form-control" value="Phòng Hạ tầng &amp; Mạng CNTT UTH" required />
          </div>
          <div class="col-md-6">
            <label for="itChannelKey" class="form-label small fw-bold">Mã xác thực Kênh IT (Key) <span class="text-danger">*</span></label>
            <input type="text" id="itChannelKey" name="channel_key" class="form-control font-monospace" value="<?= htmlspecialchars($prefillKey) ?>" placeholder="Nhập X-IT-Channel-Key do Admin cấp" required />
          </div>
        </div>

        <div class="row g-3 mb-3">
          <div class="col-md-4">
            <label for="itCategory" class="form-label small fw-bold">Loại thông báo <span class="text-danger">*</span></label>
            <select id="itCategory" name="category" class="form-select" onchange="syncItCategoryFields()">
              <option value="outage">🔴 Báo Sự cố dịch vụ</option>
              <option value="maintenance">🛠️ Báo Kế hoạch Bảo trì</option>
              <option value="recovery">🟢 Báo Đã Hoàn thành / Khôi phục</option>
              <option value="warning">🟠 Cảnh báo sớm</option>
            </select>
          </div>
          <div class="col-md-4">
            <label for="itServiceId" class="form-label small fw-bold">Dịch vụ liên quan</label>
            <select id="itServiceId" name="service_id" class="form-select">
              <option value="">-- Toàn bộ hệ thống CNTT --</option>
              <?php foreach ($services as $s): ?>
                <option value="<?= (int) $s['id'] ?>"><?= htmlspecialchars((string) $s['name']) ?></option>
              <?php endforeach; ?>
            </select>
          </div>
          <div class="col-md-4">
            <label for="itPriority" class="form-label small fw-bold">Mức độ ưu tiên</label>
            <select id="itPriority" name="priority" class="form-select">
              <option value="normal">Bình thường</option>
              <option value="high" selected>Cao</option>
              <option value="urgent">Khẩn cấp</option>
              <option value="low">Thấp</option>
            </select>
          </div>
        </div>

        <div class="row g-3 mb-3 d-none" id="itMaintWindowRow">
          <div class="col-md-6">
            <label for="itSchedAt" class="form-label small fw-bold">Thời gian bắt đầu dự kiến</label>
            <input type="datetime-local" id="itSchedAt" name="scheduled_at" class="form-control" value="<?= date('Y-m-d\TH:i') ?>" />
          </div>
          <div class="col-md-6">
            <label for="itExpEnd" class="form-label small fw-bold">Dự kiến hoàn thành</label>
            <input type="datetime-local" id="itExpEnd" name="expected_end" class="form-control" value="<?= date('Y-m-d\TH:i', strtotime('+2 hours')) ?>" />
          </div>
        </div>

        <div class="mb-3">
          <label for="itTitle" class="form-label small fw-bold">Tiêu đề thông báo <span class="text-danger">*</span></label>
          <input type="text" id="itTitle" name="title" class="form-control" placeholder="VD: Máy chủ Thư viện số bị quá tải cần xử lý" required />
        </div>

        <div class="mb-4">
          <label for="itContent" class="form-label small fw-bold">Nội dung chi tiết / Kết quả khắc phục <span class="text-danger">*</span></label>
          <textarea id="itContent" name="content" class="form-control" rows="4" placeholder="Mô tả tình trạng sự cố, phạm vi bảo trì hoặc xác nhận đã hoàn thành khắc phục để Admin cập nhật trạng thái..." required></textarea>
        </div>

        <button type="submit" class="btn btn-uth w-100 py-2 rounded-3">
          <i class="fa-solid fa-paper-plane me-2"></i>Gửi Thông Báo Về Trang Admin UTH STATUS
        </button>
      </form>
    </div>
  </div>

  <script>
    function syncItCategoryFields() {
      var cat = document.getElementById('itCategory')?.value || 'outage';
      var row = document.getElementById('itMaintWindowRow');
      var titleEl = document.getElementById('itTitle');
      if (row) row.classList.toggle('d-none', cat !== 'maintenance');
      if (titleEl && !titleEl.value.trim()) {
        if (cat === 'outage') titleEl.placeholder = 'VD: Sự cố gián đoạn kết nối LMS / Thư viện số';
        else if (cat === 'maintenance') titleEl.placeholder = 'VD: Bảo trì định kỳ nâng cấp hạ tầng mạng';
        else if (cat === 'recovery') titleEl.placeholder = 'VD: Đã hoàn tất xử lý & khôi phục dịch vụ bình thường';
      }
    }
    syncItCategoryFields();
  </script>
</body>
</html>
