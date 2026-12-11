-- ============================================================
-- Migration: Xác thực OTP qua Email khi Sinh viên Đăng nhập / Đăng ký
-- ============================================================

CREATE TABLE IF NOT EXISTS `auth_otps` (
    `id`           INT UNSIGNED NOT NULL AUTO_INCREMENT,
    `purpose`      ENUM('student_login', 'student_register', 'password_reset') NOT NULL,
    `user_id`      INT UNSIGNED DEFAULT NULL,
    `email`        VARCHAR(191) NOT NULL,
    `otp_hash`     CHAR(64)     NOT NULL,
    `payload_json` TEXT         DEFAULT NULL,
    `attempts`     TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `expires_at`   DATETIME     NOT NULL,
    `consumed_at`  DATETIME     DEFAULT NULL,
    `ip_address`   VARCHAR(45)  DEFAULT NULL,
    `created_at`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_auth_otps_lookup`  (`purpose`, `email`, `consumed_at`),
    KEY `idx_auth_otps_created` (`created_at`),
    CONSTRAINT `fk_auth_otps_user`
        FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `auth_otps`
    MODIFY COLUMN `purpose` ENUM('student_login', 'student_register', 'password_reset') NOT NULL;
