package sh.christian.ozone.jetstream

/**
 * Decompress a Zstandard-compressed byte array and return the decompressed data.
 */
internal expect suspend fun decompressZstd(data: ByteArray): ByteArray?
