<?php
/**
 * UTH STATUS – Kiểm tra & Gợi ý Email Sinh viên Đại học GTVT TP.HCM (@ut.edu.vn)
 * File: config/student_email.php
 *
 * Quy tắc cấu trúc email sinh viên UTH:
 *   <tên><chữ cái đầu của họ và tên đệm><4 số cuối MSSV>@ut.edu.vn
 *   Ví dụ: Nguyễn Minh Hiển, MSSV 2251121311 => hiennm1311@ut.edu.vn
 */

declare(strict_types=1);

/**
 * Chuẩn hóa chuỗi tiếng Việt có dấu sang ASCII chữ thường, chỉ giữ chữ cái a-z và khoảng trắng.
 */
function normalizeVietnameseToAscii(string $text): string
{
    $text = trim($text);
    if ($text === '') {
        return '';
    }

    $map = [
        'á' => 'a', 'à' => 'a', 'ả' => 'a', 'ã' => 'a', 'ạ' => 'a',
        'ă' => 'a', 'ắ' => 'a', 'ằ' => 'a', 'ẳ' => 'a', 'ẵ' => 'a', 'ặ' => 'a',
        'â' => 'a', 'ấ' => 'a', 'ầ' => 'a', 'ẩ' => 'a', 'ẫ' => 'a', 'ậ' => 'a',
        'Á' => 'a', 'À' => 'a', 'Ả' => 'a', 'Ã' => 'a', 'Ạ' => 'a',
        'Ă' => 'a', 'Ắ' => 'a', 'Ằ' => 'a', 'Ẳ' => 'a', 'Ẵ' => 'a', 'Ặ' => 'a',
        'Â' => 'a', 'Ấ' => 'a', 'Ầ' => 'a', 'Ẩ' => 'a', 'Ẫ' => 'a', 'Ậ' => 'a',
        'đ' => 'd', 'Đ' => 'd',
        'é' => 'e', 'è' => 'e', 'ẻ' => 'e', 'ẽ' => 'e', 'ẹ' => 'e',
        'ê' => 'e', 'ế' => 'e', 'ề' => 'e', 'ể' => 'e', 'ễ' => 'e', 'ệ' => 'e',
        'É' => 'e', 'È' => 'e', 'Ẻ' => 'e', 'Ẽ' => 'e', 'Ẹ' => 'e',
        'Ê' => 'e', 'Ế' => 'e', 'Ề' => 'e', 'Ể' => 'e', 'Ễ' => 'e', 'Ệ' => 'e',
        'í' => 'i', 'ì' => 'i', 'ỉ' => 'i', 'ĩ' => 'i', 'ị' => 'i',
        'Í' => 'i', 'Ì' => 'i', 'Ỉ' => 'i', 'Ĩ' => 'i', 'Ị' => 'i',
        'ó' => 'o', 'ò' => 'o', 'ỏ' => 'o', 'õ' => 'o', 'ọ' => 'o',
        'ô' => 'o', 'ố' => 'o', 'ồ' => 'o', 'ổ' => 'o', 'ỗ' => 'o', 'ộ' => 'o',
        'ơ' => 'o', 'ớ' => 'o', 'ờ' => 'o', 'ở' => 'o', 'ỡ' => 'o', 'ợ' => 'o',
        'Ó' => 'o', 'Ò' => 'o', 'Ỏ' => 'o', 'Õ' => 'o', 'Ọ' => 'o',
        'Ô' => 'o', 'Ố' => 'o', 'Ồ' => 'o', 'Ổ' => 'o', 'Ỗ' => 'o', 'Ộ' => 'o',
        'Ơ' => 'o', 'Ớ' => 'o', 'Ờ' => 'o', 'Ở' => 'o', 'Ỡ' => 'o', 'Ợ' => 'o',
        'ú' => 'u', 'ù' => 'u', 'ủ' => 'u', 'ũ' => 'u', 'ụ' => 'u',
        'ư' => 'u', 'ứ' => 'u', 'ừ' => 'u', 'ử' => 'u', 'ữ' => 'u', 'ự' => 'u',
        'Ú' => 'u', 'Ù' => 'u', 'Ủ' => 'u', 'Ũ' => 'u', 'Ụ' => 'u',
        'Ư' => 'u', 'Ứ' => 'u', 'Ừ' => 'u', 'Ử' => 'u', 'Ữ' => 'u', 'Ự' => 'u',
        'ý' => 'y', 'ỳ' => 'y', 'ỷ' => 'y', 'ỹ' => 'y', 'ỵ' => 'y',
        'Ý' => 'y', 'Ỳ' => 'y', 'Ỷ' => 'y', 'Ỹ' => 'y', 'Ỵ' => 'y',
    ];

    $ascii = strtolower(strtr($text, $map));
    $ascii = preg_replace('/[^a-z]+/', ' ', $ascii) ?? '';
    return trim($ascii);
}

/**
 * Sinh danh sách tiền tố hợp lệ (phần chữ trước 4 số cuối MSSV) từ Họ và Tên.
 *
 * @return string[] Tiền tố đầu tiên là tiền tố chuẩn đầy đủ (ví dụ: hiennm).
 */
function buildUthEmailPrefixes(string $fullName): array
{
    $normalized = normalizeVietnameseToAscii($fullName);
    if ($normalized === '') {
        return [];
    }

    $words = preg_split('/\s+/', $normalized, -1, PREG_SPLIT_NO_EMPTY);
    if (!is_array($words) || count($words) < 2) {
        return [];
    }

    $givenName = (string) array_pop($words);
    $initials  = '';
    foreach ($words as $word) {
        $initials .= substr($word, 0, 1);
    }

    if ($givenName === '' || $initials === '') {
        return [];
    }

    $prefixes = [$givenName . $initials];
    // Tên có >= 4 từ (ví dụ Nguyễn Thị Minh Thư -> 3 chữ đầu họ đệm) chấp nhận thêm dạng rút gọn 2 chữ đầu/cuối.
    if (count($words) + 1 >= 4 && strlen($initials) >= 3) {
        $prefixes[] = $givenName . substr($initials, 0, 2);
        $prefixes[] = $givenName . substr($initials, -2);
    }

    return array_values(array_unique($prefixes));
}

/**
 * Trích xuất 4 chữ số cuối từ Mã số sinh viên / Tên đăng nhập nếu có.
 */
function extractStudentIdLast4(string $username): ?string
{
    if (preg_match('/(\d{4})$/', trim($username), $matches)) {
        return $matches[1];
    }
    return null;
}

/**
 * Gợi ý địa chỉ email sinh viên UTH chuẩn từ Họ và tên + Mã số sinh viên.
 */
function suggestUthStudentEmail(string $fullName, string $username): ?string
{
    $prefixes = buildUthEmailPrefixes($fullName);
    $last4    = extractStudentIdLast4($username);
    if (empty($prefixes) || $last4 === null) {
        return null;
    }
    return $prefixes[0] . $last4 . '@ut.edu.vn';
}

/**
 * Kiểm tra địa chỉ email có đúng cấu trúc email sinh viên UTH hay không.
 *
 * @return array{ok:bool, email:string, suggested:?string, error:?string}
 */
function validateUthStudentEmail(string $email, string $fullName = '', string $username = ''): array
{
    $normalized = strtolower(trim($email));
    $suggested  = suggestUthStudentEmail($fullName, $username);

    $formatError = 'Email đăng ký phải là email sinh viên UTH có cấu trúc <tên><chữ cái đầu họ đệm><4 số cuối MSSV>@ut.edu.vn (Ví dụ: hiennm1311@ut.edu.vn).';

    if (!filter_var($normalized, FILTER_VALIDATE_EMAIL) || !preg_match('/^([a-z]{2,40})(\d{4})@ut\.edu\.vn$/', $normalized, $matches)) {
        return [
            'ok'        => false,
            'email'     => $normalized,
            'suggested' => $suggested,
            'error'     => $suggested !== null
                ? "{$formatError} Gợi ý theo thông tin bạn nhập: {$suggested}."
                : $formatError,
        ];
    }

    $letters = $matches[1];
    $digits  = $matches[2];

    if ($fullName !== '') {
        $prefixes = buildUthEmailPrefixes($fullName);
        if (!empty($prefixes) && !in_array($letters, $prefixes, true)) {
            $hint = $suggested !== null
                ? "Email gợi ý theo họ tên và MSSV của bạn là: {$suggested}."
                : "Phần chữ trước 4 số cuối phải khớp mẫu \"{$prefixes[0]}\" theo họ và tên đã nhập.";
            return [
                'ok'        => false,
                'email'     => $normalized,
                'suggested' => $suggested,
                'error'     => "Phần tên email sinh viên chưa khớp với Họ và tên đã nhập (<tên><chữ cái đầu họ đệm>). {$hint}",
            ];
        }
    }

    if ($username !== '') {
        $last4 = extractStudentIdLast4($username);
        if ($last4 !== null && $digits !== $last4) {
            $hint = $suggested !== null ? " Gợi ý đúng: {$suggested}." : '';
            return [
                'ok'        => false,
                'email'     => $normalized,
                'suggested' => $suggested,
                'error'     => "4 số cuối trong email ({$digits}) phải trùng với 4 số cuối của Mã số sinh viên ({$last4}).{$hint}",
            ];
        }
    }

    return [
        'ok'        => true,
        'email'     => $normalized,
        'suggested' => $suggested,
        'error'     => null,
    ];
}
