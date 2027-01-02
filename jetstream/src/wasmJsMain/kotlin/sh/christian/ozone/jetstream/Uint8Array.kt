package sh.christian.ozone.jetstream

@OptIn(ExperimentalWasmJsInterop::class)
@JsName("Uint8Array")
internal external class Uint8Array(length: Int) : JsAny {
  val length: Int
  operator fun get(index: Int): Int
  operator fun set(index: Int, value: Int)
}

internal fun ByteArray.toUint8Array(): Uint8Array {
  return Uint8Array(size).also { destination ->
    forEachIndexed { index, byte -> destination[index] = byte.toInt() and 0xff }
  }
}

internal fun Uint8Array.toByteArray(): ByteArray {
  return ByteArray(length) { index -> this[index].toByte() }
}
