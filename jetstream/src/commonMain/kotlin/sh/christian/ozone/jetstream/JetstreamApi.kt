package sh.christian.ozone.jetstream

import io.ktor.client.HttpClient
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.websocket.WebSocketException
import io.ktor.client.plugins.websocket.wss
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.websocket.CloseReason
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.readReason
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import network.bsky.jetstream.GetBlockQueryParams
import network.bsky.jetstream.GetSegmentQueryParams
import network.bsky.jetstream.ListSegmentsQueryParams
import network.bsky.jetstream.ListSegmentsResponse
import network.bsky.jetstream.PlanSnapshotRequest
import network.bsky.jetstream.PlanSnapshotResponse
import network.bsky.jetstream.SubscribeMessage
import network.bsky.jetstream.SubscribeOptionsUpdate
import network.bsky.jetstream.SubscribeQueryParams
import network.bsky.jetstream.SubscribeSourcedMessage
import sh.christian.ozone.BlueskyJson
import sh.christian.ozone.api.model.JsonContent.Companion.encodeAsJsonContent
import sh.christian.ozone.api.xrpc.XrpcSerializersModule
import sh.christian.ozone.api.xrpc.defaultHttpClient
import sh.christian.ozone.api.xrpc.toAtpModel
import sh.christian.ozone.api.xrpc.withXrpcConfiguration

/** Implementation of the Jetstream v2 streaming and archive APIs. */
class JetstreamApi(httpClient: HttpClient) : JetstreamInterface {

  /** Construct a new instance using a free-form [hostName]. */
  constructor(hostName: String) : this(
    defaultHttpClient.config {
      install(DefaultRequest) {
        url.host = hostName
      }
    }
  )

  /** Construct a new instance using a defined [host]. */
  constructor(host: JetstreamHost) : this("jetstream.${host.region}.bsky.network")

  /** Construct a new instance using the [US_EAST][JetstreamHost.US_EAST] region. */
  constructor() : this(JetstreamHost.US_EAST)

  private val client: HttpClient = httpClient.withXrpcConfiguration(XrpcSerializersModule)

  override suspend fun subscribe(params: SubscribeQueryParams): Flow<SubscribeMessage> = flow {
    subscribe(params) {
      if (params.requireHello == true) {
        // Send the filters immediately for this overload, since otherwise there's no way to send
        // them over the websocket later and start receiving messages.
        updateSubscription(
          SubscribeOptionsUpdate(
            wantedCollections = params.wantedCollections,
            wantedDids = params.wantedDids,
            maxMessageSizeBytes = params.maxMessageSizeBytes,
          )
        )
      }

      emitAll(messages)
    }
  }

  override suspend fun subscribe(
    params: SubscribeQueryParams,
    block: suspend SubscriptionContext.() -> Unit,
  ) {
    client.wss(
      path = "/subscribe",
      request = { params.asList().forEach { (key, value) -> parameter(key, value) } },
    ) {
      DefaultSubscriptionContext(outgoing, messages()).block()
    }
  }

  override suspend fun listSegments(params: ListSegmentsQueryParams): ListSegmentsResponse =
    client.get("/xrpc/network.bsky.jetstream.listSegments") {
      params.asList().forEach { (key, value) -> parameter(key, value) }
    }.toAtpModel()

  override suspend fun planSnapshot(request: PlanSnapshotRequest): PlanSnapshotResponse =
    client.post("/xrpc/network.bsky.jetstream.planSnapshot") {
      headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
      setBody(BlueskyJson.encodeToString(request))
    }.toAtpModel()

  override suspend fun getSegment(params: GetSegmentQueryParams): ByteArray =
    client.get("/xrpc/network.bsky.jetstream.getSegment") {
      params.asList().forEach { (key, value) -> parameter(key, value) }
    }.toAtpModel<ByteArray>()

  override suspend fun getBlock(params: GetBlockQueryParams): ByteArray =
    client.get("/xrpc/network.bsky.jetstream.getBlock") {
      params.asList().forEach { (key, value) -> parameter(key, value) }
    }.toAtpModel<ByteArray>()

  private fun DefaultWebSocketSession.messages(): Flow<SubscribeMessage> = flow {
    for (frame in incoming) {
      val data = when (frame) {
        is Frame.Binary -> {
          // Zstd-compressed JSON
          decompressZstd(frame.data) ?: continue
        }
        is Frame.Text -> {
          // Raw JSON
          frame.data
        }
        is Frame.Close -> {
          // Closing frame with termination cause.
          checkCloseReason(frame.readReason())
          return@flow
        }
        is Frame.Ping,
        is Frame.Pong -> {
          // Ignored
          continue
        }
        else -> {
          // Ignored
          continue
        }
      }
      emit(BlueskyJson.decodeFromString(SubscribeMessage.serializer(), data.decodeToString()))
    }

    // Some Ktor engines consume the close frame and publish its reason after incoming closes.
    checkCloseReason(closeReason.await())
  }

  private fun checkCloseReason(reason: CloseReason?) {
    if (reason == null) {
      throw WebSocketException("Jetstream WebSocket closed without a reason.")
    }

    when (reason.knownReason) {
      CloseReason.Codes.NORMAL,
      CloseReason.Codes.GOING_AWAY -> return
      else -> {
        val detail = if (reason.message.isEmpty()) "." else ": ${reason.message}"
        throw WebSocketException("Jetstream WebSocket closed with code ${reason.code}$detail")
      }
    }
  }

  private class DefaultSubscriptionContext(
    private val outgoing: SendChannel<Frame>,
    override val messages: Flow<SubscribeMessage>,
  ) : SubscriptionContext {
    override suspend fun updateSubscription(message: SubscribeOptionsUpdate) {
      val update = SubscribeSourcedMessage(
        type = "options_update",
        payload = BlueskyJson.encodeAsJsonContent(message),
      )
      outgoing.send(Frame.Text(BlueskyJson.encodeToString(update)))
    }
  }
}
