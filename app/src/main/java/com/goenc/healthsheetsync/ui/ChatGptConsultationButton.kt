package com.goenc.healthsheetsync.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.goenc.healthsheetsync.data.LabResultsUiState
import com.goenc.healthsheetsync.export.HEALTH_CONSULTATION_MESSAGE
import com.goenc.healthsheetsync.export.HealthCsvShareExporter
import com.goenc.healthsheetsync.export.buildHealthConsultationText
import com.goenc.healthsheetsync.export.hasHealthConsultationRecords
import com.goenc.healthsheetsync.health.HealthDebugUiState
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ChatGptConsultationButton(lab: LabResultsUiState, health: HealthDebugUiState, birthDate: LocalDate?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val hasRecords = hasHealthConsultationRecords(lab, health, birthDate)
    OutlinedButton(
        onClick = {
            preparing = true
            status = null
            scope.launch {
                try {
                    val file = withContext(Dispatchers.IO) {
                        val text = buildHealthConsultationText(lab, health, birthDate = birthDate)
                        createConsultationFile(context, text)
                    }
                    status = shareConsultationFile(context, file)
                } catch (_: IOException) {
                    status = "相談用ファイルを作成できません。端末の空き容量を確認してください。"
                } finally {
                    preparing = false
                }
            }
        },
        enabled = hasRecords && !health.isLoading && !lab.isLoading && !preparing,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (preparing) "相談用ファイルを作成中" else "ChatGPTに相談")
    }
    Text(
        status ?: if (hasRecords || health.isLoading || lab.isLoading) {
            "生年月日・年齢・身長と、全期間の検査結果・健康記録を1つのファイルにして添付します。送信はChatGPTで行います。"
        } else {
            "添付できる検査結果や健康記録がありません。"
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

private const val CONSULTATION_FILE_PREFIX = "検査結果と健康記録_"

private fun createConsultationFile(context: Context, text: String): File {
    val directory = File(context.cacheDir, HealthCsvShareExporter.CSV_EXPORT_DIR)
    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create the shared export directory")
    val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    directory.listFiles()?.forEach { file ->
        if (file.name.startsWith(CONSULTATION_FILE_PREFIX) && file.extension == "txt" && file.lastModified() in 1 until cutoff) {
            file.delete()
        }
    }
    val file = File.createTempFile(CONSULTATION_FILE_PREFIX, ".txt", directory)
    try {
        file.writeText(text, Charsets.UTF_8)
    } catch (error: IOException) {
        file.delete()
        throw error
    }
    return file
}

private fun shareConsultationFile(context: Context, file: File): String {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, "検査結果と健康記録.txt")
    val intent = Intent(Intent.ACTION_SEND).apply {
        setPackage("com.openai.chatgpt")
        type = "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, HEALTH_CONSULTATION_MESSAGE)
        clipData = ClipData.newUri(context.contentResolver, "検査結果と健康記録", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        context.startActivity(intent)
        "ChatGPTで添付を確認して送信してください。"
    } catch (_: ActivityNotFoundException) {
        file.delete()
        "添付先が見つかりません。ChatGPTアプリをインストールまたは更新してください。"
    } catch (_: SecurityException) {
        file.delete()
        "ChatGPTにファイルを添付できませんでした。もう一度お試しください。"
    }
}
