package com.platelog.offline

import com.platelog.offline.ml.ModelConfig
import com.platelog.offline.util.Jalali
import com.platelog.offline.util.Persian
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JalaliTest {
    @Test fun knownDates() {
        assertEquals("1405/09/21", Jalali.fromGregorian(2026, 12, 12).format())
        assertEquals("1400/01/01", Jalali.fromGregorian(2021, 3, 21).format())
        assertEquals("1403/01/01", Jalali.fromGregorian(2024, 3, 20).format())
        assertEquals("1405/01/01", Jalali.fromGregorian(2026, 3, 21).format())
        assertEquals("1402/07/01", Jalali.fromGregorian(2023, 9, 23).format())
        assertEquals("1378/10/11", Jalali.fromGregorian(2000, 1, 1).format())
        assertEquals("1404/12/29", Jalali.fromGregorian(2026, 3, 20).format())
    }
}

class PersianTest {
    @Test fun digitConversion() {
        assertEquals("۱۲۳۴۵۶۷۸۹۰", Persian.toPersianDigits("1234567890"))
        assertEquals("1234567890", Persian.toAsciiDigits("۱۲۳۴۵۶۷۸۹۰"))
        assertEquals("1234567890", Persian.toAsciiDigits("١٢٣٤٥٦٧٨٩٠"))
        assertEquals("12", Persian.digitsOnly("۱۲۳۴", 2))
    }

    @Test fun plateDisplay() {
        val p = Persian.parsePlate("12 ب 345 - ایران 38")
        assertNotNull(p)
        assertEquals("۱۲ ب ۳۴۵ ایران ۳۸", p!!.display())
    }

    @Test fun parseVariants() {
        assertNotNull(Persian.parsePlate("۱۲ب۳۴۵۳۸"))
        assertNotNull(Persian.parsePlate("12ب34538"))
        assertNotNull(Persian.parsePlate("12 الف 345 38"))
        assertNull(Persian.parsePlate("1ب34538"))
        assertNull(Persian.parsePlate("garbage"))
    }

    @Test fun searchNeedleIsCompatibleAcrossDigitScripts() {
        assertEquals(Persian.searchNeedle("۱۲ ب"), Persian.searchNeedle("12 ب"))
    }

    @Test fun letterNormalisation() {
        assertEquals("الف", Persian.normalizeLetter("ا"))
        assertEquals("ک", Persian.normalizeLetter("ك"))
        assertEquals("ی", Persian.normalizeLetter("ي"))
        assertTrue(Persian.plateLetters.contains("ب"))
        for (l in listOf("چ", "ح", "خ", "ذ", "ر", "ض", "ظ", "غ")) assertEquals(l, Persian.matchLetter(l))
        assertEquals(32, Persian.plateLetters.size)
        assertEquals("چ", Persian.parsePlate("12 چ 345 38")?.letter)
        assertEquals("الف", Persian.parsePlate("27 ا 324 38")?.letter)
    }
}

class LabelParsingTest {
    @Test fun arrayAndObjectForms() {
        assertEquals(listOf("0", "1", "ب"), ModelConfig.parseLabels("[\"0\",\"1\",\"ب\"]"))
        assertEquals(listOf("0", "1", "ب"), ModelConfig.parseLabels("{\"0\":\"0\",\"1\":\"1\",\"2\":\"ب\"}"))
        assertEquals(listOf("0", "ب"), ModelConfig.parseLabels("{\"labels\":[\"0\",\"ب\"]}"))
    }
}
