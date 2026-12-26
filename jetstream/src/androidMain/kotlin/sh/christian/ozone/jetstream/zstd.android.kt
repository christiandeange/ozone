package sh.christian.ozone.jetstream

import com.github.luben.zstd.Zstd
import com.github.luben.zstd.ZstdDictDecompress

private val dictionary by lazy {
  JetstreamApi::class.java.getResourceAsStream("/files/zstd_dictionary.bin")!!.use {
    ZstdDictDecompress(it.readBytes())
  }
}

internal actual suspend fun decompressZstd(data: ByteArray): ByteArray? {
  return Zstd.decompress(data, dictionary, 10 * 1024 * 1024)
}
