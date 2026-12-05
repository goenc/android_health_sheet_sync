package com.goenc.healthsheetsync.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BirthDateSettingsTest {
    @Test
    fun parsesFullWidthDigitsAndKeyboardMinusSigns() {
        assertEquals(LocalDate.of(1980, 8, 15), parseBirthDate("１９８０−０８−１５", LocalDate.of(2026, 1, 1)))
    }

    @Test
    fun rejectsFutureAndInvalidBirthDates() {
        val today = LocalDate.of(2026, 1, 1)

        assertNull(parseBirthDate("2026-01-02", today))
        assertNull(parseBirthDate("1981-02-29", today))
    }
}
