package sh.christian.ozone.jetstream

import com.atproto.sync.SubscribeReposAccountStatus
import com.atproto.sync.SubscribeReposSync
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.websocket.WebSocketException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.headersOf
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import network.bsky.jetstream.SubscribeEventsCommitOperation
import network.bsky.jetstream.SubscribeEventsInfoName
import network.bsky.jetstream.SubscribeEventsMessage
import network.bsky.jetstream.SubscribeEventsMessageUnion
import network.bsky.jetstream.SubscribeEventsQueryParams
import sh.christian.ozone.api.Did
import sh.christian.ozone.api.response.AtpException
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SubscribeEventsTest {
  private val sync = $$"""
    {
      "$type": "message",
      "payload": {
        "$type": "network.bsky.jetstream.subscribeEvents#sync",
        "seq": 4294967297,
        "did": "did:plc:one",
        "time": "2026-11-15T00:00:00.123456Z",
        "witnessedAt": "2026-11-15T00:00:01.234567Z",
        "sync": {
          "seq": 123,
          "did": "did:plc:one",
          "blocks": { "$bytes": "AQID/w" },
          "rev": "3msx2efqjtc27",
          "time": "2026-11-14T23:59:59Z"
        }
      }
    }
  """.trimIndent()

  @Test
  fun subscribesOnCollectionWithV2ProtocolAndRepeatedFilters() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Text(sync))
    val engine = websocketEngine(socket)
    HttpClient(engine) {
      defaultRequest { url("https://jetstream.example.com") }
    }.use { client ->
      val api: JetstreamInterface = JetstreamApi(client)
      val flow = api.subscribeEvents(
        SubscribeEventsQueryParams(
          cursor = 4294967297L,
          kinds = listOf("sync", "commit"),
          dids = listOf(Did("did:plc:one"), Did("did:plc:two")),
          collections = listOf("app.bsky.feed.post", "app.bsky.graph.*"),
          maxMessageSizeBytes = 4294967295L,
        )
      )
      assertTrue(engine.requestHistory.isEmpty())
      val event = assertIs<SubscribeEventsMessageUnion.Sync>(flow.first()).value
      assertEquals(4294967297L, event.seq)
      assertEquals(Did("did:plc:one"), event.did)
      assertEquals(Instant.parse("2026-11-15T00:00:00.123456Z"), event.time)
      assertEquals(Instant.parse("2026-11-15T00:00:01.234567Z"), event.witnessedAt)
      assertEquals(123L, event.sync.seq)
      assertEquals(Instant.parse("2026-11-14T23:59:59Z"), event.sync.time)
      assertEquals("3msx2efqjtc27", event.sync.rev)
      assertContentEquals(byteArrayOf(1, 2, 3, -1), event.sync.blocks)

      val request = engine.requestHistory.single()
      assertEquals(URLProtocol.WSS, request.url.protocol)
      assertEquals("jetstream.example.com", request.url.host)
      assertEquals("/xrpc/network.bsky.jetstream.subscribeEvents", request.url.encodedPath)
      assertEquals("xrpc.v1.json", request.headers[HttpHeaders.SecWebSocketProtocol])
      val query = request.url.parameters
      assertEquals(setOf("cursor", "kinds", "dids", "collections", "maxMessageSizeBytes"), query.names())
      assertEquals("4294967297", query["cursor"])
      assertEquals(listOf("sync", "commit"), query.getAll("kinds"))
      assertEquals(listOf("did:plc:one", "did:plc:two"), query.getAll("dids"))
      assertEquals(listOf("app.bsky.feed.post", "app.bsky.graph.*"), query.getAll("collections"))
      assertEquals("4294967295", query["maxMessageSizeBytes"])
      assertFalse(socket.outgoing.tryReceive().getOrNull() is Frame.Text)
    }
  }

  @Test
  fun sharedRepoSyncModelSupportsJetstreamJsonAndRelayCbor() {
    val blocks = byteArrayOf(1, 2, 3, -1)
    val repoSync = SubscribeReposSync(
      seq = 123L,
      did = Did("did:plc:one"),
      blocks = blocks,
      rev = "3msx2efqjtc27",
      time = Instant.parse("2026-11-14T23:59:59Z"),
    )
    val json = JetstreamJson.encodeToString(repoSync)
    val encoded = JetstreamJson.parseToJsonElement(json).jsonObject.getValue("blocks")
    assertEquals(JsonPrimitive("AQID/w=="), encoded.jsonObject["\$bytes"])
    assertContentEquals(blocks, JetstreamJson.decodeFromString<SubscribeReposSync>(json).blocks)

    val cbor = Cbor { alwaysUseByteString = true }
    val bytes = cbor.encodeToByteArray(repoSync)
    assertContentEquals(blocks, cbor.decodeFromByteArray<SubscribeReposSync>(bytes).blocks)
  }

  @Test
  fun emitsCursorNoticesAndEveryEventKindInOrder() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Text($$"""
      {"$type":"message","payload":{
        "$type":"network.bsky.jetstream.subscribeEvents#info","name":"OutdatedCursor","message":"Cursor clamped"
      }}
    """.trimIndent()))
    socket.incoming.send(Frame.Text(sync))
    socket.incoming.send(event("identity", 4294967298L, """
      "identity":{"did":"did:plc:one","seq":124,"time":"2026-11-15T00:00:01Z","handle":"one.test"}
    """))
    socket.incoming.send(event("account", 4294967299L, """
      "account":{"did":"did:plc:one","seq":125,"time":"2026-11-15T00:00:02Z","active":false,"status":"deactivated"}
    """))
    socket.incoming.send(event("commit", 4294967300L, $$"""
      "rev":"3msx2efqjtc27","operation":"create","collection":"app.bsky.feed.post","rkey":"key","cid":"bafytest",
      "record":{"$type":"app.bsky.feed.post","text":"hello"}
    """))
    socket.incoming.send(event("commit", 4294967301L, """
      "rev":"3msx2efqjtc28","operation":"delete","collection":"app.bsky.feed.post","rkey":"key"
    """))
    socket.incoming.close()
    socket.closeReason.complete(CloseReason(CloseReason.Codes.NORMAL, "done"))

    HttpClient(websocketEngine(socket)).use { client ->
      val events = JetstreamApi(client).subscribeEvents().toList()
      assertEquals(6, events.size)
      val info = assertIs<SubscribeEventsMessageUnion.Info>(events[0]).value
      assertEquals(SubscribeEventsInfoName.OutdatedCursor, info.name)
      assertEquals("Cursor clamped", info.message)
      assertIs<SubscribeEventsMessageUnion.Sync>(events[1])
      val identity = assertIs<SubscribeEventsMessageUnion.Identity>(events[2]).value
      assertEquals(124L, identity.identity.seq)
      assertEquals("one.test", identity.identity.handle.toString())
      assertNull(identity.witnessedAt)
      val account = assertIs<SubscribeEventsMessageUnion.Account>(events[3]).value
      assertEquals(125L, account.account.seq)
      assertFalse(account.account.active)
      assertEquals(SubscribeReposAccountStatus.Deactivated, account.account.status)
      val create = assertIs<SubscribeEventsMessageUnion.Commit>(events[4]).value
      assertEquals(SubscribeEventsCommitOperation.Create, create.operation)
      assertEquals(JsonPrimitive("hello"), create.record!!.decodeAs<JsonObject>()["text"])
      val delete = assertIs<SubscribeEventsMessageUnion.Commit>(events[5]).value
      assertEquals(SubscribeEventsCommitOperation.Delete, delete.operation)
      assertNull(delete.record)
      assertNull(delete.cid)
    }
  }

  @Test
  fun serverErrorFailsCollectionAfterBufferedEvents() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Text(sync))
    socket.incoming.send(Frame.Text($$"""{"$type":"error","error":"ConsumerTooSlow","message":"Too far behind"}"""))
    socket.incoming.send(Frame.Close(CloseReason(CloseReason.Codes.NORMAL, "done")))
    HttpClient(websocketEngine(socket)).use { client ->
      val received = mutableListOf<SubscribeEventsMessage>()
      val error = assertFailsWith<WebSocketException> {
        JetstreamApi(client).subscribeEvents().toList(received)
      }
      assertIs<SubscribeEventsMessageUnion.Sync>(received.single())
      assertContains(error.message.orEmpty(), "ConsumerTooSlow")
      assertContains(error.message.orEmpty(), "Too far behind")
    }
  }

  @Test
  fun reportsLateCloseReasonAfterDeliveringBufferedEvents() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Text(sync))
    socket.incoming.close()
    HttpClient(websocketEngine(socket)).use { client ->
      val received = mutableListOf<SubscribeEventsMessage>()
      val error = assertFailsWith<WebSocketException> {
        JetstreamApi(client).subscribeEvents().collect {
          received += it
          launch {
            socket.closeReason.complete(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "invalid filter"))
          }
        }
      }
      assertIs<SubscribeEventsMessageUnion.Sync>(received.single())
      assertContains(error.message.orEmpty(), "1008")
      assertContains(error.message.orEmpty(), "invalid filter")
    }
  }

  @Test
  fun explicitCloseFrameReportsCustomCodeAndReason() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Close(CloseReason(4001, "custom failure")))
    HttpClient(websocketEngine(socket)).use { client ->
      val error = assertFailsWith<WebSocketException> { JetstreamApi(client).subscribeEvents().toList() }
      assertContains(error.message.orEmpty(), "4001")
      assertContains(error.message.orEmpty(), "custom failure")
    }
  }

  @Test
  fun retryAfterMissingCloseReasonReopensSocketWithSameFilters() = runTest {
    val disconnected = TestSocket(coroutineContext)
    disconnected.incoming.close()
    disconnected.closeReason.complete(null)
    val reconnected = TestSocket(coroutineContext)
    reconnected.incoming.send(Frame.Text(sync))
    val engine = websocketEngine(disconnected, reconnected)
    HttpClient(engine).use { client ->
      val flow = JetstreamApi(client).subscribeEvents(SubscribeEventsQueryParams(kinds = listOf("sync")))
      val message = flow.retry(1) { it is WebSocketException }.first()
      assertIs<SubscribeEventsMessageUnion.Sync>(message)
      assertEquals(listOf("sync", "sync"), engine.requestHistory.map { it.url.parameters["kinds"] })
    }
  }

  @Test
  fun goingAwayCompletesNormally() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Text(sync))
    socket.incoming.send(Frame.Close(CloseReason(CloseReason.Codes.GOING_AWAY, "goodbye")))
    HttpClient(websocketEngine(socket)).use { client ->
      assertIs<SubscribeEventsMessageUnion.Sync>(JetstreamApi(client).subscribeEvents().toList().single())
    }
  }

  @Test
  fun firstStopsCollectingBeforeAnAbnormalClose() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Text(sync))
    socket.incoming.close()
    socket.closeReason.complete(CloseReason(CloseReason.Codes.INTERNAL_ERROR, "server error"))
    HttpClient(websocketEngine(socket)).use { client ->
      assertIs<SubscribeEventsMessageUnion.Sync>(JetstreamApi(client).subscribeEvents().first())
    }
  }

  @Test
  fun malformedMessageFailsCollection() = runTest {
    for (frame in listOf(
      Frame.Text($$"""{"$type":"message"}"""),
      event("sync", 1L, "\"sync\":{}"),
    )) {
      val socket = TestSocket(coroutineContext)
      socket.incoming.send(frame)
      HttpClient(websocketEngine(socket)).use { client ->
        assertFailsWith<SerializationException> { JetstreamApi(client).subscribeEvents().first() }
      }
    }
  }

  @Test
  fun unexpectedBinaryFrameFailsUncompressedStream() = runTest {
    val socket = TestSocket(coroutineContext)
    socket.incoming.send(Frame.Binary(true, sync.encodeToByteArray()))
    socket.incoming.send(Frame.Text(sync))
    HttpClient(websocketEngine(socket)).use { client ->
      assertFailsWith<WebSocketException> { JetstreamApi(client).subscribeEvents().first() }
    }
  }

  @Test
  fun dictionaryErrorReachesCollectorBeforeWebSocketUpgrade() = runTest {
    val engine = MockEngine {
      respond(
        """{"error":"DictionaryNotFound","message":"Dictionary retired"}""",
        status = HttpStatusCode.NotFound,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    HttpClient(engine).use { client ->
      val events = JetstreamApi(client).subscribeEvents(SubscribeEventsQueryParams(zstdDictionary = 42))
      val failure = assertFailsWith<AtpException> { events.first() }
      assertEquals("DictionaryNotFound", failure.error?.error)
      assertEquals("/xrpc/network.bsky.jetstream.getZstdDictionary", engine.requestHistory.single().url.encodedPath)
    }
  }

  @Test
  fun rejectsMessageSizeOutsideUnsigned32BitRange() {
    assertFailsWith<IllegalArgumentException> { SubscribeEventsQueryParams(maxMessageSizeBytes = -1) }
    assertFailsWith<IllegalArgumentException> { SubscribeEventsQueryParams(maxMessageSizeBytes = 4294967296L) }
  }

  @Test
  fun compressedStreamFetchesTheRequestedDictionaryAndDecodesBinaryEnvelopes() = runTest {
    val socket = TestSocket(coroutineContext)
    // Zstd level 3 with a checksum, using the uncompressed frame itself as a raw dictionary.
    val dictionary = $$"""{"$type":"message","payload":""" +
        $$"""{"$type":"network.bsky.jetstream.subscribeEvents#info","name":"FutureCursor"}}"""
    socket.incoming.send(Frame.Binary(true, Base64.decode("KLUv/SRrTQAAAAIA7saEaAtAX4uPmA==")))
    val engine = MockEngine { request ->
      if (request.url.protocol == URLProtocol.WSS) {
        socket.response()
      } else {
        respond(
          dictionary.encodeToByteArray(),
          headers = headersOf(HttpHeaders.ContentType, "application/octet-stream"),
        )
      }
    }
    HttpClient(engine) {
      defaultRequest { url("https://jetstream.example.com") }
    }.use { client ->
      val events = JetstreamApi(client).subscribeEvents(SubscribeEventsQueryParams(zstdDictionary = 42))
      assertTrue(engine.requestHistory.isEmpty())
      val info = assertIs<SubscribeEventsMessageUnion.Info>(events.first()).value
      assertEquals(SubscribeEventsInfoName.FutureCursor, info.name)
      val (download, subscription) = engine.requestHistory
      assertEquals("jetstream.example.com", download.url.host)
      assertEquals("/xrpc/network.bsky.jetstream.getZstdDictionary", download.url.encodedPath)
      assertEquals("42", download.url.parameters["id"])
      assertEquals("42", subscription.url.parameters["zstdDictionary"])
    }
  }

  private fun event(kind: String, seq: Long, fields: String) = Frame.Text(
    $$"""
      {
        "$type": "message",
        "payload": {
          "$type": "network.bsky.jetstream.subscribeEvents#$$kind",
          "seq": $$seq,
          "did": "did:plc:one",
          "time": "2026-11-15T00:00:00Z",
          $$fields
        }
      }
    """.trimIndent()
  )
}
