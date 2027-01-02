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
  fun decodesDictionaryFramesWithoutAContentSize() = runTest {
    val original = ByteArray(64 * 1024) { it.toByte() }
    val compressed = compressZstd(original, includeSize = false)
    assertEquals(-1L, Zstd.getFrameContentSize(compressed))
    assertContentEquals(original, decompressZstd(compressed))
  }

  @Test
  fun decodesConcatenatedFrames() = runTest {
    val first = "first".encodeToByteArray()
    val second = "second".encodeToByteArray()
    assertContentEquals(first + second, decompressZstd(compressZstd(first) + compressZstd(second)))
  }

  @Test
  fun rejectsOversizedOutputWithOrWithoutAContentSize() = runTest {
    val oversized = ByteArray(10 * 1024 * 1024 + 1)
    for (includeSize in listOf(true, false)) {
      val compressed = compressZstd(oversized, includeSize)
      val error = assertFailsWith<ZstdException> { decompressZstd(compressed) }
      assertEquals(Zstd.errDstSizeTooSmall(), error.errorCode)
    }
  }

  @Test
  fun rejectsInvalidFrames() = runTest {
    assertFailsWith<ZstdException> { decompressZstd(byteArrayOf(1, 2, 3)) }
    val frame = compressZstd("truncated".encodeToByteArray())
    assertFailsWith<ZstdException> { decompressZstd(frame.copyOf(frame.size - 1)) }
  }

  @Test
  fun decodesEmptyContent() = runTest {
    assertContentEquals(byteArrayOf(), decompressZstd(byteArrayOf()))
    assertContentEquals(byteArrayOf(), decompressZstd(compressZstd(byteArrayOf())))
  }
}
