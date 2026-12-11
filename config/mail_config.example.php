<?php
/**
 * UTH STATUS — Cấu hình SMTP Gmail mẫu để gửi OTP xác thực qua Email.
 *
 * Hướng dẫn:
 *   1. Sao chép file này thành `config/mail_config.local.php` (đã nằm trong .gitignore).
 *   2. Điền Gmail và App Password 16 ký tự (Google Account -> Bảo mật -> Mật khẩu ứng dụng).
 *   3. Hoặc cấu hình qua biến môi trường: UTH_SMTP_HOST, UTH_SMTP_PORT, UTH_SMTP_ENCRYPTION,
 *      UTH_SMTP_USER, UTH_SMTP_PASS, UTH_SMTP_FROM_EMAIL, UTH_SMTP_FROM_NAME.
 */

return [
    'host'       => 'smtp.gmail.com',
    'port'       => 587,
    'encryption' => 'tls', // 'tls' (port 587) hoặc 'ssl' (port 465)
    'username'   => '',    // Ví dụ: your.gmail@gmail.com
    'password'   => '',    // App Password 16 ký tự của Gmail
    'from_email' => '',    // Để trống sẽ dùng 'username'
    'from_name'  => 'UTH STATUS',
    'timeout'    => 15,
];
