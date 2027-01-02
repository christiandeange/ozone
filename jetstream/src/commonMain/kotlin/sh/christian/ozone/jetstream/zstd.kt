package sh.christian.ozone.jetstream

/** Reuse a prepared dictionary for the lifetime of one subscription. */
@Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
internal expect class ZstdDecompressor(dictionary: ByteArray) : AutoCloseable {
  suspend fun decompress(data: ByteArray): ByteArray?

  override fun close()
}
