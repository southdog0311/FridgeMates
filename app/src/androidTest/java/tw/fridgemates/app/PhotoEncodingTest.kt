package tw.fridgemates.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoEncodingTest {
    @Test fun scaledJpegRetainsLandscapeProportionWithinFirestoreLimit() {
        val original = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        try {
            original.eraseColor(android.graphics.Color.rgb(240, 110, 55))
            val photo = encodePhoto(original)
            assertTrue(photo.length in 1..80000)
            val buffer = Base64.decode(photo, Base64.DEFAULT)
            val dimensions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(buffer, 0, buffer.size, dimensions)
            assertEquals(480, dimensions.outWidth)
            assertEquals(320, dimensions.outHeight)
        } finally {
            original.recycle()
        }
    }
}
