package sh.christian.ozone.jetstream

import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals

class ZstdDecompressorTest {
  @Test
  fun concurrentSubscriptionsUseIndependentDictionaries() = runTest {
    val first = "v2 dictionary content 1234567".encodeToByteArray()
    val second = "v2 dictionary content 7654321".encodeToByteArray()
    // A frame without a declared content size, containing one back-reference to the raw dictionary.
    val frame = Base64.decode("KLUv/QAANQAAAAEA4FZA")
    ZstdDecompressor(first).use { a ->
      assertContentEquals(first, a.decompress(frame))
      ZstdDecompressor(second).use { b ->
        assertContentEquals(second, b.decompress(frame))
      }
      assertContentEquals(first, a.decompress(frame))
    }
  }
}
