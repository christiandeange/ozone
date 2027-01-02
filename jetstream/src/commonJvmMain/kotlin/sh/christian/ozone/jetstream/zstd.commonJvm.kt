package sh.christian.ozone.jetstream

import com.github.luben.zstd.Zstd
import com.github.luben.zstd.ZstdDictDecompress
import com.github.luben.zstd.ZstdException

private const val MAX_DECOMPRESSED_SIZE = 10 * 1024 * 1024
private const val INITIAL_BUFFER_SIZE = 4 * 1024

@Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
internal actual class ZstdDecompressor actual constructor(
  dictionary: ByteArray,
) : AutoCloseable {
  private val dictionary = ZstdDictDecompress(dictionary)

  actual suspend fun decompress(data: ByteArray): ByteArray? {
    if (data.isEmpty()) return data

    val frameSize = Zstd.getFrameContentSize(data)
    if (frameSize > MAX_DECOMPRESSED_SIZE) {
      throw ZstdException(
        Zstd.errDstSizeTooSmall(),
        "Jetstream event exceeds $MAX_DECOMPRESSED_SIZE bytes",
      )
    }

    // The header can omit the size or describe only the first of several concatenated frames.
    var capacity = if (frameSize >= 0) frameSize.toInt() else INITIAL_BUFFER_SIZE
    while (true) {
      try {
        return Zstd.decompress(data, dictionary, capacity)
      } catch (e: ZstdException) {
        if (e.errorCode != Zstd.errDstSizeTooSmall() || capacity == MAX_DECOMPRESSED_SIZE) throw e
        capacity = (capacity * 2).coerceIn(INITIAL_BUFFER_SIZE, MAX_DECOMPRESSED_SIZE)
      }
    }
  }

  actual override fun close() = dictionary.close()
}
