@file:OptIn(ExperimentalWasmJsInterop::class)

package sh.christian.ozone.jetstream

import kotlinx.coroutines.CompletableDeferred
import kotlin.io.encoding.Base64

@JsName("Uint8Array")
internal external class Uint8Array(length: Int) : JsAny {
  val length: Int
  operator fun get(index: Int): Int
  operator fun set(index: Int, value: Int)
}

@JsFun("(zstd) => new zstd.Simple()")
private external fun createDecompressor(zstd: Zstd): ZstdSimple

@JsFun("(zstd, dictionaryBytes) => new zstd.Dict.Decompression(dictionaryBytes)")
private external fun createDictionary(
  zstd: Zstd,
  dictionaryBytes: Uint8Array,
): ZstdDecompressionDictionary

private val decompressor by lazy {
  Decompressor(Base64.decode(zstdDictionaryBase64).toUint8Array())
}

internal actual suspend fun decompressZstd(data: ByteArray): ByteArray? {
  return decompressor.decompress(data)
}

private class Decompressor(dictionaryBytes: Uint8Array) {
  private val decompressor = CompletableDeferred<ZstdSimple>()
  private val dictionary = CompletableDeferred<ZstdDecompressionDictionary>()

  init {
    ZstdCodec.run { zstd ->
      decompressor.complete(createDecompressor(zstd))
      dictionary.complete(createDictionary(zstd, dictionaryBytes))
    }
  }

  suspend fun decompress(data: ByteArray): ByteArray? {
    return decompressor.await()
      .decompressUsingDict(data.toUint8Array(), dictionary.await())
      ?.toByteArray()
  }
}

private fun ByteArray.toUint8Array(): Uint8Array = Uint8Array(size).also { destination ->
  forEachIndexed { index, byte -> destination[index] = byte.toInt() and 0xff }
}

private fun Uint8Array.toByteArray(): ByteArray = ByteArray(length) { index -> this[index].toByte() }
