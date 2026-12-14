package tw.fridgemates.app

import androidx.compose.foundation.layout.*

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

fun parseGroupInvite(value: String): String? {
    val text = value.trim()
    val code = text.removePrefix("fridgemates://join/")
    return code.takeIf { it.matches(Regex("[a-f0-9]{32}([a-f0-9]{32})?")) }
}

fun groupQrMatrix(groupId: String) = QRCodeWriter().encode("fridgemates://join/$groupId", BarcodeFormat.QR_CODE, 600, 600)

@Composable
fun GroupQrDialog(groupId: String, name: String, dismiss: () -> Unit) {
    val bitmap = remember(groupId) {
        val matrix = groupQrMatrix(groupId)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val clipboard = LocalContext.current.getSystemService(android.content.ClipboardManager::class.java)
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("邀請加入 $name") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Image(bitmap, "空間邀請 QR Code", Modifier.size(240.dp))
                Text("請夥伴在「我的空間」點選「加入空間」→「掃描加入」，再確認加入。")
            }
        },
        confirmButton = {
            TextButton(onClick = { clipboard.setPrimaryClip(ClipData.newPlainText("FridgeMates 邀請碼", groupId)); copied = true }) {
                Glyph(if (copied) R.drawable.ic_check else R.drawable.ic_copy, size = 18)
                Spacer(Modifier.width(6.dp))
                Text(if (copied) "已複製邀請碼" else "複製邀請碼")
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("關閉") } },
    )
}


