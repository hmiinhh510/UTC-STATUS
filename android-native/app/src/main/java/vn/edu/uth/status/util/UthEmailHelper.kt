package vn.edu.uth.status.util

import java.text.Normalizer

object UthEmailHelper {
    private val VIETNAMESE_MAP = mapOf(
        'đ' to 'd',
        'Đ' to 'd'
    )

    fun normalizeVietnameseToAscii(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            sb.append(VIETNAMESE_MAP[ch] ?: ch)
        }
        val decomposed = Normalizer.normalize(sb.toString(), Normalizer.Form.NFD)
        val noMarks = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noMarks.lowercase()
            .replace(Regex("[^a-z]+"), " ")
            .trim()
    }

    fun suggestUthStudentEmail(fullName: String, username: String): String? {
        val normalizedName = normalizeVietnameseToAscii(fullName)
        val words = normalizedName.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size < 2) return null

        val givenName = words.last()
        val initials = words.dropLast(1).joinToString("") { it.take(1) }
        if (givenName.isEmpty() || initials.isEmpty()) return null

        val last4Match = Regex("(\\d{4})$").find(username.trim()) ?: return null
        val last4 = last4Match.groupValues[1]

        return "$givenName$initials$last4@ut.edu.vn"
    }
}
