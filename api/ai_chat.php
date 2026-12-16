<?php
declare(strict_types=1);

/**
 * UTH STATUS – Autonomous AI Agent API Endpoint v3.0
 * GET  /api/ai_chat.php -> Trạng thái sẵn sàng, vai trò & công cụ của UTH AI Agent
 * POST /api/ai_chat.php -> Thực thi hội thoại AI Agent, gọi tool, xác nhận thao tác Admin
 */

header('Content-Type: application/json; charset=UTF-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Auth-Token');
header('X-Content-Type-Options: nosniff');

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'OPTIONS') {
    http_response_code(204);
    exit;
}

require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/ai_config.php';
require_once __DIR__ . '/../config/ai_agent.php';
require_once __DIR__ . '/../config/maintenance_lock.php';
require_once __DIR__ . '/../config/mobile_auth.php';

if (session_status() === PHP_SESSION_NONE) {
    session_start();
}

try {
    $aiPdo = Database::getInstance();
    authenticateBearerToken($aiPdo);
    enforceApiMaintenanceLock($aiPdo);
} catch (Throwable $e) {
    error_log('[AI Chat Maintenance Check Error] ' . $e->getMessage());
}

$method = strtoupper((string) ($_SERVER['REQUEST_METHOD'] ?? 'GET'));

// ── GET Endpoint: Trạng thái & năng lực của UTH AI Agent ──────────────────────
if ($method === 'GET') {
    $settings = loadAiSettings();
    $hasKey   = !empty($settings['gemini_api_key'] ?? '') || !empty(getenv('GEMINI_API_KEY'));

    $actor = [
        'authenticated' => false,
        'role'          => 'guest',
    ];
    try {
        $pdo   = Database::getInstance();
        $actor = resolveAgentActor($pdo);
    } catch (Throwable $e) {
        error_log('[AI Agent GET Actor Error] ' . $e->getMessage());
    }

    $role = (string) ($actor['role'] ?? 'guest');
    echo json_encode([
        'success'             => true,
        'agent_mode'          => true,
        'user_role'           => $role,
        'available_tools'     => getAgentToolNamesForRole($role),
        'message'             => 'UTH AI Agent v3.0 sẵn sàng tự động thực thi tác vụ.',
        'providers'           => [
            'gemini_available' => $hasKey,
            'smart_offline'    => true,
            'agent_planner'    => true,
            'active_model'     => $settings['gemini_model'] ?? 'gemini-1.5-flash',
            'sound_enabled'    => $settings['sound_enabled'] ?? true,
        ],
        'default_suggestions' => defaultSuggestionsForRole($role),
    ], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT);
    exit;
}

if ($method !== 'POST') {
    http_response_code(405);
    echo json_encode([
        'success' => false,
        'error'   => 'Phương thức HTTP không được hỗ trợ. Vui lòng sử dụng POST.',
    ], JSON_UNESCAPED_UNICODE);
    exit;
}

// ── Rate Limiting bảo vệ hệ thống (Tối đa 40 requests / phút / session) ───────
$now = time();
if (!isset($_SESSION['ai_chat_rate'])) {
    $_SESSION['ai_chat_rate'] = ['count' => 0, 'start' => $now];
}

if ($now - $_SESSION['ai_chat_rate']['start'] > 60) {
    $_SESSION['ai_chat_rate'] = ['count' => 1, 'start' => $now];
} else {
    $_SESSION['ai_chat_rate']['count']++;
    if ($_SESSION['ai_chat_rate']['count'] > 40) {
        http_response_code(429);
        echo json_encode([
            'success' => false,
            'error'   => 'Bạn đang gửi yêu cầu quá nhanh. Vui lòng đợi vài giây và thử lại.',
        ], JSON_UNESCAPED_UNICODE);
        exit;
    }
}

// ── Đọc dữ liệu đầu vào (JSON body hoặc $_POST) ───────────────────────────────
$rawInput = file_get_contents('php://input');
$data = [];
if (is_string($rawInput) && $rawInput !== '') {
    $decoded = json_decode($rawInput, true);
    if (is_array($decoded)) {
        $data = $decoded;
    }
}

$userMessage   = trim((string) ($data['message'] ?? $_POST['message'] ?? ''));
$confirmAction = is_array($data['confirm_action'] ?? null)
    ? $data['confirm_action']
    : (is_array($_POST['confirm_action'] ?? null) ? $_POST['confirm_action'] : null);
$history = $data['history'] ?? $_POST['history'] ?? [];
if (!is_array($history)) {
    $history = [];
}

if ($userMessage === '' && $confirmAction === null) {
    http_response_code(400);
    echo json_encode([
        'success' => false,
        'error'   => 'Vui lòng nhập nội dung câu hỏi hoặc yêu cầu trước khi gửi.',
    ], JSON_UNESCAPED_UNICODE);
    exit;
}

if (mb_strlen($userMessage, 'UTF-8') > 1000) {
    http_response_code(400);
    echo json_encode([
        'success' => false,
        'error'   => 'Nội dung yêu cầu quá dài (tối đa 1000 ký tự).',
    ], JSON_UNESCAPED_UNICODE);
    exit;
}

$startTime = microtime(true);

try {
    $pdo      = Database::getInstance();
    $settings = loadAiSettings();
    $actor    = resolveAgentActor($pdo);

    $agentResponse = runUthAiAgent($pdo, $actor, $userMessage, $history, $settings, $confirmAction);

    if (empty($agentResponse['success'])) {
        http_response_code(400);
        echo json_encode([
            'success'     => false,
            'agent_mode'  => true,
            'user_role'   => $actor['role'],
            'error'       => $agentResponse['error'] ?? 'Không thể thực thi yêu cầu.',
            'tool_traces' => $agentResponse['tool_traces'] ?? [],
        ], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT);
        exit;
    }

    $elapsedMs          = round((microtime(true) - $startTime) * 1000, 1);
    $defaultSuggestions = defaultSuggestionsForRole((string) $actor['role']);

    echo json_encode([
        'success'              => true,
        'agent_mode'           => true,
        'user_role'            => $actor['role'],
        'message'              => $agentResponse['message'],
        'provider'             => $agentResponse['provider'] ?? 'agent_planner',
        'model'                => $agentResponse['model'] ?? 'UTH AI Agent v3.0',
        'tool_traces'          => $agentResponse['tool_traces'] ?? [],
        'pending_confirmation' => $agentResponse['pending_confirmation'] ?? null,
        'refresh_ui'           => !empty($agentResponse['refresh_ui']),
        'actions'              => $agentResponse['actions'] ?? [],
        'suggestions'          => !empty($agentResponse['suggestions']) ? $agentResponse['suggestions'] : $defaultSuggestions,
        'response_time_ms'     => $elapsedMs,
        'timestamp'            => date('H:i:s - d/m/Y'),
    ], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT);
} catch (Throwable $e) {
    http_response_code(500);
    echo json_encode([
        'success' => false,
        'error'   => 'Đã xảy ra lỗi khi xử lý yêu cầu AI Agent: ' . $e->getMessage(),
    ], JSON_UNESCAPED_UNICODE);
}
