package tw.fridgemates.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

internal fun productCode(value: String): String? {
    val digits = value.filterNot { it.isWhitespace() || it == '-' }
    if (digits.length !in listOf(8, 12, 13, 14) || digits.any { it !in '0'..'9' } || digits.all { it == '0' }) return null
    val sum = digits.dropLast(1).reversed().mapIndexed { index, digit ->
        digit.digitToInt() * if (index % 2 == 0) 3 else 1
    }.sum()
    if ((10 - sum % 10) % 10 != digits.last().digitToInt()) return null
    return digits
}

internal fun expandUpce(code: String): String? =
    code.takeIf { it.length == 8 && it.all { digit -> digit in '0'..'9' } }
        ?.let(com.google.zxing.oned.UPCEReader::convertUPCEtoUPCA)

internal fun barcodeKey(code: String) = code.trimStart('0')

internal class BarcodeCatalog(private val context: Context, owner: String) {
    private val prefs = context.getSharedPreferences("food_barcodes_" + owner, Context.MODE_PRIVATE)
    fun find(code: String): String? = prefs.getString(barcodeKey(code), null)
    suspend fun findBundled(code: String): String? = withContext(Dispatchers.IO) {
        try {
            val file = synchronized(bundledLock) {
                val destination = File(context.cacheDir, "off-taiwan-303-release.db")
                if (!destination.exists()) {
                    val temporary = File(context.cacheDir, "off-taiwan-303-release.tmp")
                    context.assets.open("catalog/off-taiwan.db").use { input ->
                        temporary.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!temporary.renameTo(destination)) throw java.io.IOException("無法安裝離線資料")
                }
                destination
            }
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT name FROM products WHERE code = ?", arrayOf(barcodeKey(code))).use { rows ->
                    if (rows.moveToFirst()) rows.getString(0) else null
                }
            }
        } catch (_: java.io.IOException) {
            null
        } catch (_: android.database.sqlite.SQLiteException) {
            null
        }
    }

    fun remember(code: String, name: String) {
        if (productCode(code) != null && name.isNotBlank())
            prefs.edit().putString(barcodeKey(code), name.trim().take(80)).apply()
    }
}

private val bundledLock = Any()

internal sealed interface ProductLookup {
    data class Found(val name: String) : ProductLookup
    data object Missing : ProductLookup
    data object Offline : ProductLookup
    data object Busy : ProductLookup
}

internal fun parseProduct(json: String): ProductLookup {
    val response = JsonParser.parseString(json).asJsonObject
    if (response.get("status")?.asInt == 0) return ProductLookup.Missing
    val product = response.getAsJsonObject("product") ?: return ProductLookup.Missing
    val name = listOf("product_name_zh", "product_name_zh_hant", "product_name", "product_name_en",
        "generic_name_zh", "generic_name").firstNotNullOfOrNull { field ->
        product.get(field)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }
    }
    return if (name == null) ProductLookup.Missing else ProductLookup.Found(name.take(80))
}

internal suspend fun findProduct(code: String): ProductLookup = withContext(Dispatchers.IO) {
    val valid = productCode(code) ?: return@withContext ProductLookup.Missing
    val url = URI("https://world.openfoodfacts.org/api/v2/product/" + valid +
        ".json?fields=product_name,product_name_zh,product_name_zh_hant,product_name_en,generic_name,generic_name_zh").toURL()
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.setRequestProperty("User-Agent", "FridgeMates/3.0.3 (Android)")
        connection.setRequestProperty("Accept", "application/json")
        when (connection.responseCode) {
            200 -> connection.inputStream.bufferedReader().use { parseProduct(it.readText()) }
            404 -> ProductLookup.Missing
            429 -> ProductLookup.Busy
            else -> ProductLookup.Offline
        }
    } catch (_: java.io.IOException) {
        ProductLookup.Offline
    } catch (_: RuntimeException) {
        ProductLookup.Offline
    } finally {
        connection.disconnect()
    }
}

