package com.goenc.healthsheetsync.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class PhotoAccess { None, Selected, All }

@Composable
internal fun PhotoCameraPicker(
    onDismiss: () -> Unit,
    onSelected: (List<Uri>) -> Unit,
    onSystemPicker: () -> Unit,
    onCamera: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var access by remember { mutableStateOf(photoAccess(context)) }
    var refresh by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = photoAccess(context)
        refresh++
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                access = photoAccess(context)
                refresh++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val images by produceState<List<Uri>?>(initialValue = null, access, refresh) {
        value = if (access == PhotoAccess.None) emptyList() else withContext(Dispatchers.IO) {
            runCatching { queryPhotos(context) }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(access, images) {
        if (access == PhotoAccess.None) selected = emptyList()
        else images?.let { available -> selected = selected.filter { it in available } }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize().padding(top = 28.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("写真を選択", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("閉じる") }
                }
                TabRow(selectedTabIndex = 0) {
                    Tab(selected = true, onClick = {}, text = { Text("写真") })
                    Tab(selected = false, onClick = onCamera, text = { Text("カメラ") })
                }
                when {
                    access == PhotoAccess.None -> {
                        Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("端末の写真を表示するには、写真へのアクセスを許可してください。")
                            OutlinedButton(onClick = { permissionLauncher.launch(photoPermissions()) }) { Text("写真へのアクセスを許可") }
                            TextButton(onClick = onSystemPicker) { Text("標準の写真選択を使う") }
                        }
                    }
                    images == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    images.isNullOrEmpty() -> {
                        Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("表示できる写真がありません。")
                            if (access == PhotoAccess.Selected) {
                                TextButton(onClick = { permissionLauncher.launch(photoPermissions()) }) { Text("表示する写真を変更") }
                            }
                            TextButton(onClick = onSystemPicker) { Text("標準の写真選択を使う") }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            itemsIndexed(images.orEmpty(), key = { _, uri -> uri.toString() }) { index, uri ->
                                val checked = uri in selected
                                PhotoThumbnail(uri, index, checked) {
                                    selected = if (checked) selected - uri else selected + uri
                                }
                            }
                        }
                    }
                }
                if (access != PhotoAccess.None && !images.isNullOrEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onSystemPicker, modifier = Modifier.weight(1f)) { Text("他の写真を選ぶ") }
                        if (access == PhotoAccess.Selected) {
                            TextButton(onClick = { permissionLauncher.launch(photoPermissions()) }) { Text("表示を変更") }
                        }
                    }
                }
                Button(onClick = { onSelected(selected) }, enabled = selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(if (selected.isEmpty()) "写真を選択" else "選択した写真を共有（${selected.size}件）")
                }
            }
        }
    }
}

@Composable
private fun PhotoThumbnail(uri: Uri, index: Int, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { loadPhotoThumbnail(context, uri) }.getOrNull() }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(1f)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary) else Modifier)
        .semantics { contentDescription = "写真 ${index + 1}${if (selected) " 選択済み" else ""}" }
        .clickable(onClick = onClick)) {
        bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (selected) Text("選択中", modifier = Modifier.align(Alignment.TopEnd).background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 5.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
    }
}

private fun photoPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun photoAccess(context: Context): PhotoAccess {
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 33 && granted(Manifest.permission.READ_MEDIA_IMAGES) -> PhotoAccess.All
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PhotoAccess.Selected
        Build.VERSION.SDK_INT < 33 && granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> PhotoAccess.All
        else -> PhotoAccess.None
    }
}

private fun queryPhotos(context: Context): List<Uri> {
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    return context.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID), null, null,
        "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC")?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        buildList { while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(idColumn))) }
    }.orEmpty()
}

private fun loadPhotoThumbnail(context: Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 29) return resolver.loadThumbnail(uri, Size(240, 240), null)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 480 || bounds.outHeight / sample > 480) sample *= 2
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
}
