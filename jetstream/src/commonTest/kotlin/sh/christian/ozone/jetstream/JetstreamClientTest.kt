package sh.christian.ozone.jetstream

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import sh.christian.ozone.api.xrpc.defaultHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JetstreamClientTest {
  @Test
  fun constructingApisDoesNotCreateEngineJobs() {
    val engineJob = defaultHttpClient.engine.coroutineContext.job

    val initialJobs = engineJob.children.toSet()
    JetstreamApi()
    JetstreamApi(JetstreamHost.US_WEST)
    JetstreamApi("jetstream.example.com")
    JetstreamApi(defaultHttpClient)
    val laterJobs = engineJob.children.toSet()

    assertEquals(initialJobs, laterJobs)
  }

  @Test
  fun apiInstancesReuseTheConfiguredClientUntilTheCallerClosesIt() = runTest {
    val client = HttpClient(MockEngine) {
      engine {
        addHandler {
          respond(
            headers = headersOf(HttpHeaders.ContentType, "application/json"),
            content = """{"segments":[]}""",
          )
        }
      }
    }
    val engineJob = client.engine.coroutineContext.job
    client.use {
      JetstreamApi(client).listSegments()
      val initialJobs = engineJob.children.toSet()
      repeat(5) {
        JetstreamApi(client).listSegments()
      }
      val laterJobs = engineJob.children.toSet()

      assertEquals(initialJobs, laterJobs)
      assertEquals(HttpStatusCode.OK, client.get("/probe").status)
    }
    assertTrue(engineJob.isCompleted)
  }

  @Test
  fun clientsSharingAnEngineKeepSeparateConfigurationAndLifetimes() = runTest {
    val engine = MockEngine {
      respond("""{"segments":[]}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
    }
    engine.use {
      val engineJob = engine.coroutineContext.job
      val initialJobs = engineJob.children.toSet()
      HttpClient(engine) {
        defaultRequest { url("https://one.example.com") }
      }.use { first ->
        JetstreamApi(first).listSegments()
        val firstJobs = engineJob.children.toSet()
        HttpClient(engine) {
          defaultRequest { url("https://two.example.com") }
        }.use { second ->
          JetstreamApi(second).listSegments()
        }
        val laterJobs = engineJob.children.toSet()
        assertEquals(firstJobs, laterJobs)
        JetstreamApi(first).listSegments()
      }
      val afterDoneJobs = engineJob.children.toSet()
      assertEquals(initialJobs, afterDoneJobs)
      assertTrue(engineJob.isActive)
      assertEquals(
        listOf("one.example.com", "two.example.com", "one.example.com"),
        engine.requestHistory.map { it.url.host },
      )
    }
  }
}
