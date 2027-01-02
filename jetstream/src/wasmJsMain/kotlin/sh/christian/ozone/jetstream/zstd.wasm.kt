package sh.christian.ozone.jetstream

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(zstd, dictionaryBytes) => new zstd.Dict.Decompression(dictionaryBytes)")
private external fun createDictionary(
  zstd: Zstd,
  dictionaryBytes: Uint8Array,
): ZstdDecompressionDictionary

@Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
internal actual class ZstdDecompressor actual constructor(
  private val dictionary: ByteArray,
) : AutoCloseable {
  private var dict: ZstdDecompressionDictionary? = null
  private var closed = false

  actual suspend fun decompress(data: ByteArray): ByteArray? {
    val decoder = Codec.Instance.await()
    check(!closed) {
      "Decompressor has already been closed"
    }

    val d = dict ?: createDictionary(decoder.zstd, dictionary.toUint8Array()).also { dict = it }

    return decoder.streaming.decompressUsingDict(data = data.toUint8Array(), sizeHint = 0, dict = d)
      ?.takeIf { it.length > 0 }
      ?.toByteArray()
  }

  actual override fun close() {
    closed = true
    dict?.close()
    dict = null
  }
}
