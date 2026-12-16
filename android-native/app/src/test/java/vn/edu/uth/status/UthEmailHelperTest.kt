package vn.edu.uth.status

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.edu.uth.status.util.UthEmailHelper

class UthEmailHelperTest {
    @Test
    fun suggestUthStudentEmail_matchesUniversityRule() {
        assertEquals(
            "annv0123@ut.edu.vn",
            UthEmailHelper.suggestUthStudentEmail("Nguyễn Văn An", "2251120123")
        )
        assertEquals(
            "thuntm9988@ut.edu.vn",
            UthEmailHelper.suggestUthStudentEmail("Nguyễn Thị Minh Thư", "2251009988")
        )
        assertEquals(
            "datdq4567@ut.edu.vn",
            UthEmailHelper.suggestUthStudentEmail("Đặng Quốc Đạt", "SV4567")
        )
    }

    @Test
    fun normalizeVietnameseToAscii_stripsDiacriticsAndDStroke() {
        assertEquals("dang quoc dat", UthEmailHelper.normalizeVietnameseToAscii("Đặng Quốc Đạt"))
        assertEquals(
            "datdq4567@ut.edu.vn",
            UthEmailHelper.suggestUthStudentEmail("Đặng Quốc Đạt", "2251124567")
        )
    }

    @Test
    fun suggestUthStudentEmail_returnsNullWhenMissingLast4OrSingleWord() {
        assertNull(UthEmailHelper.suggestUthStudentEmail("An", "2251120123"))
        assertNull(UthEmailHelper.suggestUthStudentEmail("Nguyễn Văn An", "sinhvien"))
    }
}
