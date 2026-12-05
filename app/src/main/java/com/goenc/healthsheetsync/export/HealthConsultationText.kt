package com.goenc.healthsheetsync.export

import com.goenc.healthsheetsync.data.BODY_COMPOSITION_METRICS
import com.goenc.healthsheetsync.data.LabResultsUiState
import com.goenc.healthsheetsync.health.HealthDebugUiState
import com.goenc.healthsheetsync.health.NAVY_MALE_BODY_FAT_ADJUSTMENT_PERCENT
import com.goenc.healthsheetsync.health.ageOn
import com.goenc.healthsheetsync.health.heightOn
import java.time.LocalDate

internal const val HEALTH_CONSULTATION_MESSAGE =
    "これが検査結果と健康記録です。内容を受け取ったことだけ伝えてください。詳細はこの会話で後から質問します。"

internal fun hasHealthConsultationRecords(
    lab: LabResultsUiState,
    health: HealthDebugUiState,
    birthDate: LocalDate? = null,
): Boolean =
    birthDate != null || lab.records.isNotEmpty() || lab.bodyMeasurements.isNotEmpty() || health.weightRecords.isNotEmpty() ||
        health.glucoseRecords.isNotEmpty() || health.stepDailyRecords.isNotEmpty() ||
        health.manualRecords.any { it.invalidatedAt == null }

internal fun buildHealthConsultationText(
    lab: LabResultsUiState,
    health: HealthDebugUiState,
    exportDate: LocalDate = LocalDate.now(),
    birthDate: LocalDate? = null,
): String = buildString {
    appendLine(HEALTH_CONSULTATION_MESSAGE)
    appendLine()

    val heightCm = health.dailyBodySettings.heightOn(exportDate)
    val adjustment = NAVY_MALE_BODY_FAT_ADJUSTMENT_PERCENT.toBigDecimal().stripTrailingZeros().toPlainString()
    appendLine("[年齢・身長・仮推定体脂肪率]")
    birthDate?.ageOn(exportDate)?.let { age ->
        appendLine("生年月日 $birthDate")
        appendLine("年齢（${exportDate}時点） $age 歳")
    }
    appendLine("身長（${exportDate}時点） ${heightCm?.let { "$it cm" } ?: "記録なし"}")
    appendLine("身長・腹囲（ウエスト）・首回りを使い、男性用の米海軍式（ネイビー法）で体脂肪率を推定しています。")
    appendLine("推定誤差を見込んで結果に $adjustment パーセントポイントを加えた値が、アプリに表示される仮推定体脂肪率です。")
    appendLine()

    appendConsultationSection("検査結果", lab.records.sortedBy { it.targetDate }) { result ->
        append("${result.targetDate} | ${result.itemName} | ${result.value}")
        if (result.unit.isNotBlank()) append(" ${result.unit}")
        if (result.referenceRange.isNotBlank()) append(" | 基準範囲 ${result.referenceRange}")
        if (result.flag.isNotBlank()) append(" | 判定 ${result.flag}")
        appendLine()
    }

    val metricNames = BODY_COMPOSITION_METRICS.associate { it.id to it.name }
    val measurements = lab.bodyMeasurements.sortedWith(compareBy({ it.targetDate }, { it.measuredTime }))
    appendConsultationSection("体組成", measurements) { measurement ->
        append(measurement.targetDate)
        measurement.measuredTime?.let { append(" $it") }
        if (measurement.deviceModel.isNotBlank()) append(" | ${measurement.deviceModel}")
        measurement.values.forEach { value ->
            append(" | ${metricNames[value.metricId] ?: value.metricId} ${value.value}")
            if (value.unit.isNotBlank()) append(" ${value.unit}")
        }
        appendLine()
    }

    val manualRecords = health.manualRecords.filter { it.invalidatedAt == null }.sortedBy { it.measuredAt }
    appendConsultationSection("手入力の健康記録", manualRecords) { record ->
        appendLine("${record.measuredAt} | ${record.type.label} | ${record.valueText}")
    }
    appendConsultationSection("体重の測定記録", health.weightRecords.sortedBy { it.measuredAt }) { record ->
        appendLine("${record.targetDate} | ${record.measuredAt} | ${record.weightKg} kg")
    }
    appendConsultationSection("血糖値の測定記録", health.glucoseRecords.sortedBy { it.measuredAt }) { record ->
        append("${record.targetDate} | ${record.measuredAt} | ${record.bloodGlucoseMgDl} mg/dL")
        if (record.mealRelation.isNotBlank()) append(" | ${record.mealRelation}")
        appendLine()
    }
    appendConsultationSection("日別の歩数・距離", health.stepDailyRecords.sortedBy { it.targetDate }) { record ->
        append("${record.targetDate} | ${record.steps} 歩")
        record.distanceMeters?.let { append(" | $it m") }
        appendLine()
    }
}

private inline fun <T> StringBuilder.appendConsultationSection(
    title: String,
    records: List<T>,
    appendRecord: StringBuilder.(T) -> Unit,
) {
    if (records.isEmpty()) return
    appendLine("[$title]")
    records.forEach { appendRecord(it) }
    appendLine()
}
