package sh.christian.ozone.jetstream

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.InternalAPI
import io.ktor.websocket.CloseReason
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketExtension
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.CoroutineContext

internal fun websocketEngine(vararg sockets: TestSocket): MockEngine {
  val sessions = sockets.iterator()
  return MockEngine { sessions.next().response() }
}

internal class TestSocket(
  override val coroutineContext: CoroutineContext,
) : DefaultWebSocketSession {
  override var masking = false
  override var maxFrameSize = Long.MAX_VALUE
  override var pingIntervalMillis = 0L
  override var timeoutMillis = 15000L
  override val incoming = Channel<Frame>(Channel.UNLIMITED)
  override val outgoing = Channel<Frame>(Channel.UNLIMITED)
  override val extensions = emptyList<WebSocketExtension<*>>()
  override val closeReason = CompletableDeferred<CloseReason?>()

  suspend fun response() = HttpResponseData(
    statusCode = HttpStatusCode.SwitchingProtocols,
    requestTime = GMTDate(),
    headers = Headers.Empty,
    version = HttpProtocolVersion.HTTP_1_1,
    body = this,
    callContext = currentCoroutineContext() + Job(),
  )

  @OptIn(InternalAPI::class)
  override fun start(negotiatedExtensions: List<WebSocketExtension<*>>) = Unit

  override suspend fun flush() = Unit

  @Deprecated("Required by WebSocketSession")
  override fun terminate() = Unit
}
