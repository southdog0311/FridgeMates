package tw.fridgemates.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodIconRenderingTest {
    @Test fun allIconsRenderAtTileSize() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = Bitmap.createBitmap(28, 28, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val pixels = IntArray(28 * 28)
        foodIcons.forEach { icon ->
            bitmap.eraseColor(0)
            val drawable = requireNotNull(context.getDrawable(icon.art))
            drawable.setBounds(0, 0, 28, 28)
            drawable.draw(canvas)
            bitmap.getPixels(pixels, 0, 28, 0, 0, 28, 28)
            assertTrue(icon.key, pixels.count { it ushr 24 > 128 } > 60)
        }
    }
}
