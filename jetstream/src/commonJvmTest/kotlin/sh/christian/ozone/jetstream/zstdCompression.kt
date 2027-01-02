package sh.christian.ozone.jetstream

import com.github.luben.zstd.ZstdCompressCtx

private val dictionary = JetstreamApi::class.java.getResourceAsStream("/files/zstd_dictionary.bin")!!.use {
  it.readBytes()
}

internal fun compressZstd(data: ByteArray, includeSize: Boolean = true): ByteArray {
  return ZstdCompressCtx().use {
    it.loadDict(dictionary).setContentSize(includeSize).compress(data)
  }
}
