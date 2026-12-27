package sh.christian.ozone.api

import com.atproto.server.CreateAccountRequest
import com.atproto.server.CreateAccountResponse
import com.atproto.server.CreateSessionRequest
import com.atproto.server.CreateSessionResponse
import com.atproto.server.GetSessionResponse
import com.atproto.server.RefreshSessionResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import sh.christian.ozone.BlueskyJson
import sh.christian.ozone.XrpcBlueskyApi
import sh.christian.ozone.api.AuthenticatedXrpcBlueskyApi.Companion.authenticated
import sh.christian.ozone.api.response.AtpErrorDescription
import sh.christian.ozone.api.response.AtpException
import sh.christian.ozone.api.response.AtpResponse
import sh.christian.ozone.oauth.DpopKeyPair
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class AuthenticatedXrpcBlueskyApiTest {

  @Test
  fun testInitialTokensFromConstructor() = runTest {
    val tokens = BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt")
    val api = AuthenticatedXrpcBlueskyApi(HttpClient(mockEngine("")), tokens)
    assertEquals(tokens, api.authTokens.value)
  }

  @Test
  fun testFactoryUsesCurrentTokensForRequests() = runTest {
    val tokens = BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt")
    val engine = mockEngine(GetSessionResponse(handle = Handle("bob.bsky.social"), did = Did("did:plc:123")))
    val baseApi = XrpcBlueskyApi(HttpClient(engine))
    val api = baseApi.authenticated(tokens)
    assertEquals(tokens, api.authTokens.value)

    baseApi.getSession().requireResponse()
    api.getSession().requireResponse()
    api.clearCredentials()
    api.getSession().requireResponse()

    val (base, authenticated, cleared) = engine.requestHistory
    assertNull(base.headers[HttpHeaders.Authorization])
    assertEquals("Bearer accessJwt", authenticated.headers[HttpHeaders.Authorization])
    assertEquals(base.headers.getAll(HttpHeaders.Accept), authenticated.headers.getAll(HttpHeaders.Accept))
    assertNull(cleared.headers[HttpHeaders.Authorization])
  }

  @Test
  fun testCreateAccount() = runTest {
    val request = CreateAccountRequest(
      email = "bob@gmail.com",
      handle = Handle("bob.bsky.social"),
      password = "password",
    )
    val response = CreateAccountResponse(
      accessJwt = "accessJwt",
      refreshJwt = "refreshJwt",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )

    val api = AuthenticatedXrpcBlueskyApi(HttpClient(mockEngine(response)))
    assertNull(api.authTokens.value)
    api.createAccount(request)
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt"), api.authTokens.value)
  }

  @Test
  fun testCreateSession() = runTest {
    val request = CreateSessionRequest(
      identifier = "bob.bsky.social",
      password = "password",
    )
    val response = CreateSessionResponse(
      accessJwt = "accessJwt",
      refreshJwt = "refreshJwt",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )

    val api = AuthenticatedXrpcBlueskyApi(HttpClient(mockEngine(response)))
    assertNull(api.authTokens.value)
    api.createSession(request)
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt"), api.authTokens.value)
  }

  @Test
  fun testRefreshSession() = runTest {
    val response = RefreshSessionResponse(
      accessJwt = "accessJwt",
      refreshJwt = "refreshJwt",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )

    val api = AuthenticatedXrpcBlueskyApi(HttpClient(mockEngine(response)))
    assertNull(api.authTokens.value)
    api.refreshSession()
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt"), api.authTokens.value)
  }

  @Test
  fun testCreateThenRefreshSession() = runTest {
    val createRequest = CreateSessionRequest(
      identifier = "bob.bsky.social",
      password = "password",
    )
    val createResponse = CreateSessionResponse(
      accessJwt = "accessJwt-1",
      refreshJwt = "refreshJwt-1",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )
    val refreshResponse = RefreshSessionResponse(
      accessJwt = "accessJwt-2",
      refreshJwt = "refreshJwt-2",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )
    val getResponse = GetSessionResponse(
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )

    val engine = mockEngine { request ->
      when (request.url.encodedPath) {
        "/xrpc/com.atproto.server.createSession" -> BlueskyJson.encodeToString(createResponse)
        "/xrpc/com.atproto.server.refreshSession" -> BlueskyJson.encodeToString(refreshResponse)
        "/xrpc/com.atproto.server.getSession" -> BlueskyJson.encodeToString(getResponse)
        else -> error("Unexpected request: ${request.url}")
      }
    }
    val api = AuthenticatedXrpcBlueskyApi(HttpClient(engine))

    assertNull(api.authTokens.value)

    api.createSession(createRequest)
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt-1", "refreshJwt-1"), api.authTokens.value)

    api.refreshSession()
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt-2", "refreshJwt-2"), api.authTokens.value)

    api.getSession().requireResponse()
    assertEquals(
      listOf(null, "Bearer refreshJwt-1", "Bearer accessJwt-2"),
      engine.requestHistory.map { it.headers[HttpHeaders.Authorization] },
    )
  }

  @Test
  fun testDeleteSession() = runTest {
    val createRequest = CreateSessionRequest(
      identifier = "bob.bsky.social",
      password = "password",
    )
    val createResponse = CreateSessionResponse(
      accessJwt = "accessJwt",
      refreshJwt = "refreshJwt",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )

    val engine = mockEngine { request ->
      when (request.url.encodedPath) {
        "/xrpc/com.atproto.server.createSession" -> BlueskyJson.encodeToString(createResponse)
        "/xrpc/com.atproto.server.deleteSession" -> ""
        else -> error("Unexpected request: ${request.url}")
      }
    }
    val api = AuthenticatedXrpcBlueskyApi(HttpClient(engine))

    assertNull(api.authTokens.value)
    api.createSession(createRequest)
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt"), api.authTokens.value)
    api.deleteSession()
    assertNull(api.authTokens.value)
    assertEquals("Bearer refreshJwt", engine.requestHistory.last().headers[HttpHeaders.Authorization])
  }

  @Test
  fun testDeleteOAuthSessionClearsCredentialsOnEmptySuccess() = runTest {
    val api = oauthSessionForRevocation { respond("", HttpStatusCode.OK) }

    api.deleteOAuthSession()

    assertNull(api.authTokens.value)
  }

  @Test
  fun testDeleteOAuthSessionRetriesNonceChallenge() = runTest {
    var attempts = 0
    val api = oauthSessionForRevocation {
      attempts++
      when (attempts) {
        1 -> respond(
          """{"error":"use_dpop_nonce"}""",
          HttpStatusCode.BadRequest,
          headersOf(HttpHeaders.ContentType to listOf("application/json"), "DPoP-Nonce" to listOf("new-nonce")),
        )
        2 -> respond("revoked", HttpStatusCode.OK)
        else -> error("Unexpected revocation attempt")
      }
    }

    api.deleteOAuthSession()

    assertEquals(2, attempts)
    assertNull(api.authTokens.value)
  }

  @Test
  fun testDeleteOAuthSessionRetainsCredentialsOnError() = runTest {
    val error = AtpErrorDescription(error = "invalid_client", message = "Unknown client")
    val api = oauthSessionForRevocation {
      respond(
        BlueskyJson.encodeToString(error),
        HttpStatusCode.BadRequest,
        headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    val tokens = api.authTokens.value

    assertEquals(error, assertFailsWith<AtpException> { api.deleteOAuthSession() }.error)
    assertEquals(tokens, api.authTokens.value)
  }

  @Test
  fun testRejectedRefreshJwtDoesNotRetryOrClearSession() = runTest {
    val error = AtpErrorDescription(error = "ExpiredToken", message = "The refresh token expired")
    val engine = mockEngine(error = error)
    val tokens = BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt")
    val api = AuthenticatedXrpcBlueskyApi(HttpClient(engine), tokens)

    assertEquals(error, assertIs<AtpResponse.Failure<*>>(api.refreshSession()).error)
    assertEquals(error, assertIs<AtpResponse.Failure<*>>(api.deleteSession()).error)
    assertEquals(tokens, api.authTokens.value)
    assertEquals(
      listOf("/xrpc/com.atproto.server.refreshSession", "/xrpc/com.atproto.server.deleteSession"),
      engine.requestHistory.map { it.url.encodedPath },
    )
  }

  @Test
  fun testExpiredAccessJwtRefreshesAndRetriesGetSession() = runTest {
    val session = GetSessionResponse(handle = Handle("bob.bsky.social"), did = Did("did:plc:123"))
    val refresh = RefreshSessionResponse(
      accessJwt = "accessJwt-2",
      refreshJwt = "refreshJwt-2",
      handle = session.handle,
      did = session.did,
    )
    val expired = AtpErrorDescription(error = "ExpiredToken", message = "The access token expired")
    val headers = headersOf(HttpHeaders.ContentType, "application/json")
    val engine = MockEngine { request ->
      when (request.headers[HttpHeaders.Authorization]) {
        "Bearer accessJwt-1" -> respond(BlueskyJson.encodeToString(expired), HttpStatusCode.BadRequest, headers)
        "Bearer refreshJwt-1" -> respond(BlueskyJson.encodeToString(refresh), headers = headers)
        "Bearer accessJwt-2" -> respond(BlueskyJson.encodeToString(session), headers = headers)
        else -> error("Unexpected Authorization header")
      }
    }
    val initialTokens = BlueskyAuthPlugin.Tokens.Bearer("accessJwt-1", "refreshJwt-1")
    val api = AuthenticatedXrpcBlueskyApi(HttpClient(engine), initialTokens)

    assertEquals(session, api.getSession().requireResponse())
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt-2", "refreshJwt-2"), api.authTokens.value)
    assertEquals(
      listOf(
        "/xrpc/com.atproto.server.getSession",
        "/xrpc/com.atproto.server.refreshSession",
        "/xrpc/com.atproto.server.getSession",
      ),
      engine.requestHistory.map { it.url.encodedPath },
    )
  }

  @Test
  fun testLogoutDuringAutomaticRefreshKeepsSessionLoggedOut() = runTest {
    val session = SessionWithPendingRefresh()
    val request = async { session.api.getSession() }

    session.logOutBeforeRefreshReturns()
    val result = request.await()

    assertNull(session.api.authTokens.value)
    assertEquals(session.expired, assertIs<AtpResponse.Failure<*>>(result).error)
    assertEquals(1, session.engine.requestHistory.count { it.url.encodedPath == "/xrpc/com.atproto.server.getSession" })
  }

  @Test
  fun testLogoutDuringExplicitRefreshKeepsSessionLoggedOut() = runTest {
    val session = SessionWithPendingRefresh()
    val request = async { session.api.refreshSession() }

    session.logOutBeforeRefreshReturns()
    assertIs<AtpResponse.Success<*>>(request.await())

    assertNull(session.api.authTokens.value)
  }

  @Test
  fun testClearCredentials() = runTest {
    val createRequest = CreateSessionRequest(
      identifier = "bob.bsky.social",
      password = "password",
    )
    val createResponse = CreateSessionResponse(
      accessJwt = "accessJwt",
      refreshJwt = "refreshJwt",
      handle = Handle("bob.bsky.social"),
      did = Did("did:plc:123"),
    )

    val api = AuthenticatedXrpcBlueskyApi(HttpClient(mockEngine(createResponse)))

    assertNull(api.authTokens.value)
    api.createSession(createRequest)
    assertEquals(BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt"), api.authTokens.value)
    api.clearCredentials()
    assertNull(api.authTokens.value)
  }

  @Test
  fun testFailingNetworkCallDoesNotSave() = runTest {
    val createRequest = CreateSessionRequest(
      identifier = "bob.bsky.social",
      password = "password",
    )
    val error = AtpErrorDescription(
      error = "AuthFactorTokenRequired",
      message = "Needs 2FA",
    )

    val api = AuthenticatedXrpcBlueskyApi(HttpClient(mockEngine(error)))

    assertNull(api.authTokens.value)
    api.createSession(createRequest)
    assertNull(api.authTokens.value)
  }

  private suspend fun oauthSessionForRevocation(revoke: MockRequestHandler): AuthenticatedXrpcBlueskyApi {
    val engine = MockEngine { request ->
      when (request.url.encodedPath) {
        "/.well-known/oauth-authorization-server" -> respond(
          """
          {
            "issuer": "https://auth.example",
            "authorization_endpoint": "https://auth.example/authorize",
            "token_endpoint": "https://auth.example/token",
            "revocation_endpoint": "https://auth.example/revoke"
          }
          """.trimIndent(),
          headers = headersOf(HttpHeaders.ContentType, "application/json"),
        )
        "/revoke" -> revoke(request)
        else -> error("Unexpected request: ${request.url}")
      }
    }
    return AuthenticatedXrpcBlueskyApi(
      httpClient = HttpClient(engine),
      initialTokens = BlueskyAuthPlugin.Tokens.Dpop(
        auth = "access-token",
        refresh = "refresh-token",
        pdsUrl = Url("https://pds.example"),
        keyPair = DpopKeyPair.generateKeyPair(),
        clientId = "https://client.example",
        nonce = "nonce",
      ),
    )
  }

  private class SessionWithPendingRefresh {
    private val refreshStarted = CompletableDeferred<Unit>()
    private val releaseRefresh = CompletableDeferred<Unit>()

    val expired = AtpErrorDescription(error = "ExpiredToken", message = "The access token expired")

    val engine = MockEngine { request ->
      val headers = headersOf(HttpHeaders.ContentType, "application/json")
      when (request.url.encodedPath) {
        "/xrpc/com.atproto.server.getSession" -> {
          respond(BlueskyJson.encodeToString(expired), HttpStatusCode.BadRequest, headers)
        }
        "/xrpc/com.atproto.server.refreshSession" -> {
          refreshStarted.complete(Unit)
          releaseRefresh.await()
          val response = RefreshSessionResponse(
            accessJwt = "accessJwt-2",
            refreshJwt = "refreshJwt-2",
            handle = Handle("bob.bsky.social"),
            did = Did("did:plc:123"),
          )
          respond(BlueskyJson.encodeToString(response), headers = headers)
        }
        "/xrpc/com.atproto.server.deleteSession" -> {
          respond("", headers = headers)
        }
        else -> {
          error("Unexpected request: ${request.url}")
        }
      }
    }
    val api = AuthenticatedXrpcBlueskyApi(
      httpClient = HttpClient(engine),
      initialTokens = BlueskyAuthPlugin.Tokens.Bearer("accessJwt", "refreshJwt"),
    )

    suspend fun logOutBeforeRefreshReturns() {
      refreshStarted.await()
      try {
        assertIs<AtpResponse.Success<*>>(api.deleteSession())
        assertNull(api.authTokens.value)
      } finally {
        releaseRefresh.complete(Unit)
      }
    }
  }
}
