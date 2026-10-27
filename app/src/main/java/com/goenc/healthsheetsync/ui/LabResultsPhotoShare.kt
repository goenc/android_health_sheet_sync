package com.goenc.healthsheetsync.ui

import android.content.ActivityNotFoundException
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.goenc.healthsheetsync.data.buildLabResultsPrompt
import java.io.File

@Composable
internal fun LabResultsPhotoShareButton(itemNames: List<String>, enabled: Boolean) {
    PhotoShareButton(prompt = buildLabResultsPrompt(itemNames), buttonLabel = "写真をChatGPTで解析", enabled = enabled)
}

@Composable
internal fun BodyCompositionPhotoShareButton(enabled: Boolean) {
    PhotoShareButton(prompt = buildBodyCompositionPrompt(), buttonLabel = "体組成の写真をChatGPTで解析", enabled = enabled)
}

@Composable
private fun PhotoShareButton(prompt: String, buttonLabel: String, enabled: Boolean) {
    val context = LocalContext.current
    val shareContext = context.findActivity() ?: context
    var status by remember { mutableStateOf<String?>(null) }
    var showPhotoPicker by rememberSaveable { mutableStateOf(false) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraRetryPath by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = cameraPath
        cameraPath = null
        val file = path?.let(::File)
        if (success && file != null && file.isFile && file.length() > 0L) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraRetryPath = file.absolutePath
            status = shareAnalysisPhotos(context, shareContext, prompt, listOf(uri), fromCamera = true)
        } else {
            file?.delete()
            if (success) status = "撮影した写真を読み込めません。もう一度撮影してください。"
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { images ->
        if (images.isNotEmpty()) {
            status = shareAnalysisPhotos(context, shareContext, prompt, images)
        }
    }
    Column {
        OutlinedButton(onClick = { showPhotoPicker = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(buttonLabel)
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        cameraRetryPath?.let { path ->
            OutlinedButton(onClick = {
                val file = File(path)
                if (file.isFile && file.length() > 0L) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    status = shareAnalysisPhotos(context, shareContext, prompt, listOf(uri), fromCamera = true)
                } else {
                    cameraRetryPath = null
                    status = "撮影した写真がありません。もう一度撮影してください。"
                }
            }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("撮影した写真をもう一度共有") }
        }
    }
    if (showPhotoPicker) {
        PhotoCameraPicker(
            onDismiss = { showPhotoPicker = false },
            onSelected = { images ->
                showPhotoPicker = false
                status = shareAnalysisPhotos(context, shareContext, prompt, images)
            },
            onSystemPicker = {
                showPhotoPicker = false
                picker.launch("image/*")
            },
            onCamera = {
                showPhotoPicker = false
                runCatching {
                    val directory = File(context.cacheDir, "analysis_camera")
                    check(directory.isDirectory || directory.mkdirs()) { "撮影先を作成できません" }
                    cleanupOldCameraPhotos(directory, cameraRetryPath)
                    val file = File.createTempFile("capture_", ".jpg", directory)
                    cameraPath = file.absolutePath
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    camera.launch(uri)
                }.onFailure {
                    cameraPath?.let { path -> File(path).delete() }
                    cameraPath = null
                    status = "カメラを起動できません。カメラアプリと空き容量を確認してください。"
                }
            },
        )
    }
}

private fun shareAnalysisPhotos(
    context: Context,
    shareContext: Context,
    prompt: String,
    images: List<Uri>,
    fromCamera: Boolean = false,
): String {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText("検査票の解析指示", prompt))
    val intent = Intent(if (images.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = images.map { runCatching { context.contentResolver.getType(it) }.getOrNull() ?: "image/*" }
            .distinct().singleOrNull() ?: "image/*"
        putExtra(Intent.EXTRA_TEXT, prompt)
        if (images.size == 1) putExtra(Intent.EXTRA_STREAM, images.single())
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(images))
        clipData = ClipData.newUri(context.contentResolver, "検査票", images.first()).apply {
            images.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (shareContext !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        shareContext.startActivity(Intent(intent).setPackage("com.openai.chatgpt"))
        "解析指示をコピー済み。ChatGPTに本文が入らない場合は貼り付けて送信する。"
    } catch (_: ActivityNotFoundException) {
        try {
            shareContext.startActivity(Intent.createChooser(intent, "ChatGPTで検査票を解析"))
            "解析指示をコピー済み。共有先でChatGPTを選び、必要なら指示を貼り付ける。"
        } catch (_: ActivityNotFoundException) {
            if (fromCamera) "共有先がありません。ChatGPTを使える状態にして、撮影した写真をもう一度共有してください。"
            else "共有先がありません。ChatGPTを開き、コピー済みの指示と写真を添付してください。"
        } catch (_: SecurityException) {
            if (fromCamera) "写真を共有できません。撮影した写真をもう一度共有してください。"
            else "写真を共有できません。ChatGPTで写真を添付し、コピー済みの指示を貼り付けてください。"
        }
    } catch (_: SecurityException) {
        if (fromCamera) "写真を共有できません。撮影した写真をもう一度共有してください。"
        else "写真を共有できません。ChatGPTで写真を添付し、コピー済みの指示を貼り付けてください。"
    }
}

internal fun cleanupOldCameraPhotos(directory: File, retainedPath: String?) {
    val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    directory.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith("capture_") && file.name.endsWith(".jpg") &&
            file.absolutePath != retainedPath && file.lastModified() in 1 until cutoff) file.delete()
    }
}

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        val base = current.baseContext
        if (base === current) return null
        current = base
    }
    return current as? Activity
}
