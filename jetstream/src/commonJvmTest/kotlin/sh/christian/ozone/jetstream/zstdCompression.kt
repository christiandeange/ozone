package sh.christian.ozone.jetstream

import com.github.luben.zstd.ZstdCompressCtx

internal val testDictionary = "network.bsky.jetstream.subscribeEvents#sync".encodeToByteArray()

internal fun compressZstd(data: ByteArray, includeSize: Boolean = true): ByteArray {
  return ZstdCompressCtx().use {
    it.loadDict(testDictionary).setContentSize(includeSize).compress(data)
  }
}
