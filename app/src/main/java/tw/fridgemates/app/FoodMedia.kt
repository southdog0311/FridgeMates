package tw.fridgemates.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

internal fun encodePhoto(bitmap: Bitmap): String {
    val scale = minOf(1f, 480f / maxOf(bitmap.width, bitmap.height))
    val small = Bitmap.createScaledBitmap(
        bitmap, maxOf(1, (bitmap.width * scale).toInt()), maxOf(1, (bitmap.height * scale).toInt()), true
    )
    val output = ByteArrayOutputStream()
    var quality = 85
    do {
        output.reset()
        small.compress(Bitmap.CompressFormat.JPEG, quality, output)
        quality -= 15
    } while (output.size() > 58000 && quality >= 10)
    require(output.size() <= 58000) { "照片內容過於複雜，請換一張照片。" }
    return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
}

private fun readPhoto(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "無法讀取這張照片。" }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 960) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri).use {
        requireNotNull(BitmapFactory.decodeStream(it, null, options)) { "無法讀取這張照片。" }
    }
    val orientation = resolver.openInputStream(uri).use {
        requireNotNull(it)
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
    }
    val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    return encodePhoto(oriented)
}

@Composable
fun FoodPhoto(photo: String, name: String, modifier: Modifier = Modifier) {
    val bitmap = remember(photo) {
        if (photo.isBlank()) null else runCatching {
            val bytes = Base64.decode(photo, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 960) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap, "$name 的照片", modifier.fillMaxWidth().height(140.dp), contentScale = ContentScale.Crop)
    }
}

@Composable
fun PhotoEditor(
    photo: String, enabled: Boolean, update: (String) -> Unit, processing: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }

    fun convert(block: () -> String) {
        processing(true)
        error = null
        scope.launch {
            try { update(withContext(Dispatchers.IO) { block() }) }
            catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = failure.message ?: "照片讀取失敗，請重試。"
            } finally { processing(false) }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) convert { encodePhoto(bitmap) }
    }
    fun takePhoto() {
        try { camera.launch(null) }
        catch (_: android.content.ActivityNotFoundException) { error = "這台裝置沒有可使用的相機。" }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePhoto() else error = "允許相機權限後即可拍照，也可以從相簿選取。"
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) convert { readPhoto(context, uri) }
    }
    FoodPhoto(photo, "食物")
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow {
        TextButton(enabled = enabled, onClick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Glyph(R.drawable.ic_scene); Spacer(Modifier.width(6.dp)); Text("相簿") }
        TextButton(enabled = enabled, onClick = {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) takePhoto()
            else permission.launch(Manifest.permission.CAMERA)
        }) { Glyph(R.drawable.ic_camera); Spacer(Modifier.width(6.dp)); Text("拍照") }
        if (photo.isNotEmpty()) {
            TextButton(enabled = enabled, onClick = { update("") }) { Text("移除") }
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}


