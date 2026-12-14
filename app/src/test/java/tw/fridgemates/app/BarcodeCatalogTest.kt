package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test

class BarcodeCatalogTest {
    @Test fun validBarcodesAndEquivalentPadding() {
        assertEquals("3017620422003", productCode("3017 6204 22003"))
        assertNull(productCode("3017620422000"))
        assertEquals(barcodeKey("036000291452"), barcodeKey("0036000291452"))
    }

    @Test fun productNameAndMissingRecord() {
        assertEquals(ProductLookup.Found("繁體品名"),
            parseProduct("""{"status":1,"product":{"product_name":"English","product_name_zh_hant":"繁體品名"}}"""))
        assertEquals(ProductLookup.Missing, parseProduct("""{"status":0}"""))
        assertEquals(ProductLookup.Missing, parseProduct("""{"status":1,"product":{}}"""))
    }
}

