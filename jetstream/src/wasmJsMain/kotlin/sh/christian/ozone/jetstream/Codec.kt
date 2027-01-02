package sh.christian.ozone.jetstream

import kotlinx.coroutines.CompletableDeferred

// Small frames can omit the content size, so use the streaming API.
@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(zstd) => new zstd.Streaming()")
private external fun createStreamingDecompressor(zstd: Zstd): ZstdStreaming

internal class Codec(val zstd: Zstd) {
  val streaming = createStreamingDecompressor(zstd)

  companion object {
    val Instance: CompletableDeferred<Codec> by lazy {
      CompletableDeferred<Codec>().also { ready ->
        ZstdCodec.run { zstd -> ready.complete(Codec(zstd)) }
      }
    }
  }
}
