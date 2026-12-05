package com.goenc.healthsheetsync.export

import com.goenc.healthsheetsync.data.BodyCompositionMeasurement
import com.goenc.healthsheetsync.data.BodyCompositionValue
import com.goenc.healthsheetsync.data.LabResult
import com.goenc.healthsheetsync.data.LabResultsUiState
import com.goenc.healthsheetsync.health.DailyBodySetting
import com.goenc.healthsheetsync.health.DebugWeightRecord
import com.goenc.healthsheetsync.health.HealthDebugUiState
import com.goenc.healthsheetsync.health.ManualHealthRecord
import com.goenc.healthsheetsync.health.ManualRecordType
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthConsultationTextTest {
    @Test
    fun includesOlderResultsAndOriginalValuesWithDates() {
        val olderDate = LocalDate.parse("2020-01-02")
        val recentDate = LocalDate.parse("2026-11-05")
        val measuredAt = recentDate.atTime(8, 30)
        val lab = LabResultsUiState(
            records = listOf(
                LabResult(recentDate, "検査B", "陰性"),
                LabResult(olderDate, "検査A", "<0.05", "mg/dL", "0.1–0.3", "L"),
            ),
            bodyMeasurements = listOf(
                BodyCompositionMeasurement(targetDate = olderDate, values = listOf(BodyCompositionValue("bmi", "22.01", ""))),
            ),
        )
        val health = HealthDebugUiState(
            manualRecords = listOf(
                ManualHealthRecord("active", ManualRecordType.BloodPressure, measuredAt, "121/81 mmHg", null),
                ManualHealthRecord("invalid", ManualRecordType.BloodPressure, measuredAt, "180/99 mmHg", measuredAt),
            ),
            weightRecords = listOf(DebugWeightRecord(measuredAt, recentDate, "朝", 71.25, "record-id", "test", "test")),
        )

        val text = buildHealthConsultationText(lab, health)

        val olderLine = "2020-01-02 | 検査A | <0.05 mg/dL | 基準範囲 0.1–0.3 | 判定 L"
        val recentLine = "2026-11-05 | 検査B | 陰性"
        assertTrue(text.startsWith(HEALTH_CONSULTATION_MESSAGE))
        assertTrue(olderLine in text && recentLine in text && text.indexOf(olderLine) < text.indexOf(recentLine))
        assertTrue("2020-01-02 | BMI 22.01" in text)
        assertTrue("2026-11-05T08:30 | 血圧 | 121/81 mmHg" in text)
        assertTrue("2026-11-05 | 2026-11-05T08:30 | 71.25 kg" in text)
        assertFalse("180/99" in text)
        assertFalse("record-id" in text)
    }

    @Test
    fun reportsTheEffectiveHeightAndNavyAdjustment() {
        val exportDate = LocalDate.of(2026, 11, 5)
        val future = exportDate.plusDays(1)
        val health = HealthDebugUiState(dailyBodySettings = listOf(
            DailyBodySetting(future, 180.0, 1600, future.atStartOfDay()),
            DailyBodySetting(exportDate, 170.5, 1600, exportDate.atTime(9, 0)),
            DailyBodySetting(exportDate, 169.0, 1600, exportDate.atStartOfDay()),
        ))

        val text = buildHealthConsultationText(LabResultsUiState(), health, exportDate)

        assertTrue("身長（2026-11-05時点） 170.5 cm" in text)
        assertTrue("身長・腹囲（ウエスト）・首回り" in text)
        assertTrue("米海軍式（ネイビー法）" in text)
        assertTrue("3 パーセントポイントを加えた値が、アプリに表示される仮推定体脂肪率" in text)
        assertFalse("180.0 cm" in text)
    }

    @Test
    fun exportsBirthDateAndAgeAsOfTheExportDate() {
        val birthDate = LocalDate.of(1980, 8, 15)
        val lab = LabResultsUiState()
        val health = HealthDebugUiState()
        val birthday = LocalDate.of(2026, 8, 15)

        val beforeBirthday = buildHealthConsultationText(lab, health, birthday.minusDays(1), birthDate)
        val onBirthday = buildHealthConsultationText(lab, health, birthday, birthDate)

        assertTrue(hasHealthConsultationRecords(lab, health, birthDate))
        assertTrue("生年月日 1980-08-15" in beforeBirthday)
        assertTrue("年齢（2026-08-14時点） 45 歳" in beforeBirthday)
        assertTrue("年齢（2026-08-15時点） 46 歳" in onBirthday)
        assertFalse("生年月日" in buildHealthConsultationText(lab, health, birthday))
    }

    @Test
    fun invalidatedRecordsAloneDoNotEnableSharing() {
        val time = LocalDate.parse("2026-11-05").atStartOfDay()
        val health = HealthDebugUiState(
            manualRecords = listOf(ManualHealthRecord("invalid", ManualRecordType.Height, time, "170 cm", time)),
        )

        assertFalse(hasHealthConsultationRecords(LabResultsUiState(), health))
    }
}
