package sh.christian.ozone.jetstream

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import network.bsky.jetstream.GetBlockQueryParams
import network.bsky.jetstream.GetSegmentQueryParams
import network.bsky.jetstream.ListSegmentsQueryParams
import network.bsky.jetstream.PlanSnapshotRequest
import sh.christian.ozone.api.Did
import sh.christian.ozone.api.response.AtpException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JetstreamTest {
  @Test
  fun listSegmentsUsesPaginationAndDecodesLargeSequences() = runTest {
    val engine = MockEngine {
      respond(
        """
        {
            "cursor": "next",
            "segments": [
                {
                    "name": "seg_000000002a.jss",
                    "index": 42,
                    "sizeBytes": 123,
                    "checksum": "0123456789abcdef",
                    "eventCount": 10,
                    "minSeq": 4294967297,
                    "maxSeq": 4294967306,
                    "minWitnessedAt": 1794787200000000,
                    "maxWitnessedAt": 1794787200000010
                }
            ]
        }  
        """.trimIndent(),
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    HttpClient(engine).use { client ->
      val result = JetstreamApi(client).listSegments(
        ListSegmentsQueryParams(
          limit = 2,
          cursor = "opaque+/="
        )
      )
      assertEquals("next", result.cursor)
      assertEquals(4294967297L, result.segments.single().minSeq)
      assertEquals(1794787200000010L, result.segments.single().maxWitnessedAt)
    }
  }

  @Test
  fun planSnapshotPostsFiltersAndDecodesBlockRanges() = runTest {
    val engine = MockEngine {
      respond(
        """
        {
            "plannedThroughSeq": 4294967397,
            "sealedTipSeq": 4294967397,
            "segments": [
                {
                    "name": "seg_000000002a.jss",
                    "index": 42,
                    "checksum": "0123456789abcdef",
                    "minSeq": 4294967298,
                    "maxSeq": 4294967397,
                    "mode": "blocks",
                    "blocks": [
                        {
                            "first": 0,
                            "last": 2
                        }
                    ]
                }
            ],
            "stats": {
                "segmentsExamined": 1,
                "segmentsMatched": 1,
                "blocksMatched": 3,
                "entries": 1
            }
        }
        """.trimIndent(),
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    HttpClient(engine).use { client ->
      val result = JetstreamApi(client).planSnapshot(
        PlanSnapshotRequest(
          kinds = listOf("commit", "sync"),
          dids = listOf(Did("did:plc:test")),
          collections = listOf("app.bsky.feed.*"),
          afterSeq = 4294967297L,
          beforeSeq = 4294967397L,
        )
      )
      val body = engine.requestHistory.single().body.toByteArray().decodeToString()
      assertEquals(
        JsonArray(listOf(JsonPrimitive("commit"), JsonPrimitive("sync"))),
        JetstreamJson.parseToJsonElement(body).jsonObject["kinds"],
      )
      assertEquals(result.sealedTipSeq, result.plannedThroughSeq)
      assertEquals(2L, result.segments.single().blocks!!.single().last)
      assertEquals(3L, result.stats.blocksMatched)
    }
  }

  @Test
  fun jsonEndpointsReportHttpErrorsWithDescriptions() = runTest {
    for (status in listOf(
      HttpStatusCode.BadRequest,
      HttpStatusCode.Unauthorized,
      HttpStatusCode.InternalServerError,
    )) {
      val engine = MockEngine {
        respond(
          """
          {
              "error": "RequestFailed",
              "message": "Test failure"
          }
          """.trimIndent(),
          status = status,
          headers = headersOf(HttpHeaders.ContentType, "application/json")
        )
      }
      HttpClient(engine).use { client ->
        val api = JetstreamApi(client)
        val listError = assertFailsWith<AtpException> { api.listSegments() }
        assertEquals(status.value, listError.statusCode.code)
        assertEquals("RequestFailed", listError.error?.error)
        assertEquals("Test failure", listError.error?.message)
        val planError = assertFailsWith<AtpException> { api.planSnapshot() }
        assertEquals(status.value, planError.statusCode.code)
        assertEquals("RequestFailed", planError.error?.error)
        assertEquals("Test failure", planError.error?.message)
      }
    }
  }

  @Test
  fun getZstdDictionaryDefaultsToTheCurrentDictionary() = runTest {
    val bytes = byteArrayOf(0, 1, -1)
    val engine = MockEngine {
      respond(bytes, headers = headersOf(HttpHeaders.ContentType, "application/octet-stream"))
    }
    HttpClient(engine).use { client ->
      assertContentEquals(bytes, JetstreamApi(client).getZstdDictionary())
      val url = engine.requestHistory.single().url
      assertEquals("/xrpc/network.bsky.jetstream.getZstdDictionary", url.encodedPath)
      assertEquals(emptySet(), url.parameters.names())
    }
  }

  @Test
  fun archiveDownloadsPreserveBinaryBytes() = runTest {
    val bytes = byteArrayOf(0, 1, 0x80.toByte(), 0xff.toByte(), 10)
    val engine = MockEngine {
      respond(bytes, headers = headersOf(HttpHeaders.ContentType, "application/octet-stream"))
    }
    HttpClient(engine).use { client ->
      val api = JetstreamApi(client)
      assertContentEquals(bytes, api.getSegment(GetSegmentQueryParams(name = "seg_000000002a.jss")))
      assertContentEquals(
        bytes,
        api.getBlock(
          GetBlockQueryParams(
            segment = "seg_000000002a.jss",
            blockIndex = 2
          )
        )
      )
    }
  }

  @Test
  fun archiveDownloadRejectsHttpErrors() = runTest {
    for (status in listOf(
      HttpStatusCode.NotFound,
      HttpStatusCode.Unauthorized,
      HttpStatusCode.InternalServerError
    )) {
      val engine = MockEngine {
        respond(
          """
          {
              "error": "DownloadFailed"
          }
          """.trimIndent(),
          status = status,
          headers = headersOf(HttpHeaders.ContentType, "application/json"),
        )
      }
      HttpClient(engine).use { client ->
        val api = JetstreamApi(client)
        val segmentError = assertFailsWith<AtpException> {
          api.getSegment(GetSegmentQueryParams(name = "missing.jss"))
        }
        assertEquals(status.value, segmentError.statusCode.code)
        assertEquals("DownloadFailed", segmentError.error?.error)
        val blockError = assertFailsWith<AtpException> {
          api.getBlock(GetBlockQueryParams(segment = "missing.jss", blockIndex = 0))
        }
        assertEquals(status.value, blockError.statusCode.code)
        assertEquals("DownloadFailed", blockError.error?.error)
      }
    }
  }
}
