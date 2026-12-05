package com.goenc.healthsheetsync.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goenc.healthsheetsync.data.ManualRecordSaveResult
import com.goenc.healthsheetsync.data.parseBirthDate
import com.goenc.healthsheetsync.health.BodySettingHistory
import com.goenc.healthsheetsync.health.HealthDebugUiState
import com.goenc.healthsheetsync.health.ManualHealthRecordDraft
import com.goenc.healthsheetsync.health.ManualRecordType
import com.goenc.healthsheetsync.health.ageOn
import com.goenc.healthsheetsync.health.heightOn
import java.time.LocalDate

private enum class ProfileField { BirthDate, Height }

@Composable
internal fun HealthProfileSettings(
    health: HealthDebugUiState,
    birthDate: LocalDate?,
    onSaveManualRecord: (ManualHealthRecordDraft, (ManualRecordSaveResult) -> Unit) -> Unit,
    onSaveBirthDate: (LocalDate) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<ProfileField?>(null) }
    val today = LocalDate.now()
    val age = birthDate?.ageOn(today)
    val height = health.dailyBodySettings.heightOn(today)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { editing = ProfileField.BirthDate }, modifier = Modifier.weight(1f)) {
            Text(age?.let { "年齢 $it 歳" } ?: "生年月日を登録")
        }
        OutlinedButton(
            onClick = { editing = ProfileField.Height },
            enabled = !health.isLoading,
            modifier = Modifier.weight(1f),
        ) {
            Text(height?.let { "身長 ${formatDecimal(it)} cm" } ?: "身長を登録")
        }
    }

    val field = editing ?: return
    val isBirthDate = field == ProfileField.BirthDate
    val label = if (isBirthDate) "生年月日" else "身長（cm）"
    var input by rememberSaveable(field) {
        mutableStateOf(if (isBirthDate) birthDate?.toString().orEmpty() else height?.let(::formatDecimal).orEmpty())
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!saving) editing = null },
        title = { Text(if (isBirthDate) "生年月日を設定" else "身長を設定") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                label = { Text(label) },
                placeholder = { Text(if (isBirthDate) "YYYY-MM-DD" else "cm") },
                supportingText = { Text(error ?: if (isBirthDate) "年齢は生年月日から計算します。" else "今日から使う身長を入力します。") },
                isError = error != null,
                enabled = !saving,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (isBirthDate) KeyboardType.Ascii else KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                if (isBirthDate) {
                    val date = parseBirthDate(input, LocalDate.now())
                    if (date == null) {
                        error = "今日以前の日付を YYYY-MM-DD で入力してください。"
                    } else {
                        onSaveBirthDate(date)
                        editing = null
                    }
                } else {
                    val type = ManualRecordType.Height
                    val value = type.formatManualValue(input, "")
                    if (value == null || BodySettingHistory.numericValue(type, value) == null) {
                        error = "有効な身長を cm で入力してください。"
                    } else {
                        saving = true
                        onSaveManualRecord(ManualHealthRecordDraft(type, LocalDate.now().atStartOfDay(), value)) { result ->
                            saving = false
                            when (result) {
                                is ManualRecordSaveResult.Failed -> error = result.message
                                else -> editing = null
                            }
                        }
                    }
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = { editing = null }) { Text("キャンセル") } },
    )
}
