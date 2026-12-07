<?php
declare(strict_types=1);

// VARCHAR limits count Unicode characters. MariaDB TEXT is limited by bytes.
const INCIDENT_REPORT_LIMITS = [
    'reporter_name'  => ['label' => 'Họ và tên',    'max' => 100],
    'student_code'   => ['label' => 'Mã sinh viên / cán bộ', 'max' => 50],
    'reporter_email' => ['label' => 'Email liên hệ', 'max' => 150],
    'location'       => ['label' => 'Vị trí',       'max' => 150],
    'title'          => ['label' => 'Tiêu đề',      'max' => 255],
    'description'    => ['label' => 'Mô tả sự cố',  'max' => 65535, 'bytes' => true],
];
