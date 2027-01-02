package sh.christian.ozone.jetstream

import com.github.luben.zstd.Zstd
import com.github.luben.zstd.ZstdException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ZstdTest {
  @Test
  fun decodesDictionaryFramesWithoutAContentSize() = withDecompressor { decompressor ->
    val original = ByteArray(64 * 1024) { it.toByte() }
    val compressed = compressZstd(original, includeSize = false)
    assertEquals(-1L, Zstd.getFrameContentSize(compressed))
    assertContentEquals(original, decompressor.decompress(compressed))
  }

  @Test
  fun decodesConcatenatedFrames() = withDecompressor { decompressor ->
    val first = "first".encodeToByteArray()
    val second = "second".encodeToByteArray()
    assertContentEquals(first + second, decompressor.decompress(compressZstd(first) + compressZstd(second)))
  }

  @Test
  fun rejectsOversizedOutputWithOrWithoutAContentSize() = withDecompressor { decompressor ->
    val oversized = ByteArray(10 * 1024 * 1024 + 1)
    for (includeSize in listOf(true, false)) {
      val compressed = compressZstd(oversized, includeSize)
      val error = assertFailsWith<ZstdException> { decompressor.decompress(compressed) }
      assertEquals(Zstd.errDstSizeTooSmall(), error.errorCode)
    }
  }

  @Test
  fun rejectsInvalidFrames() = withDecompressor { decompressor ->
    assertFailsWith<ZstdException> { decompressor.decompress(byteArrayOf(1, 2, 3)) }
    val frame = compressZstd("truncated".encodeToByteArray())
    assertFailsWith<ZstdException> { decompressor.decompress(frame.copyOf(frame.size - 1)) }
  }

  @Test
  fun decodesEmptyContent() = withDecompressor { decompressor ->
    assertContentEquals(byteArrayOf(), decompressor.decompress(byteArrayOf()))
    assertContentEquals(byteArrayOf(), decompressor.decompress(compressZstd(byteArrayOf())))
  }

  private fun withDecompressor(block: suspend (ZstdDecompressor) -> Unit) = runTest {
    ZstdDecompressor(testDictionary).use { block(it) }
  }
}
