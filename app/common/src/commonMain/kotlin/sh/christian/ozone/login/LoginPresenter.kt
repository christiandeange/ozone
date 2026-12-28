package sh.christian.ozone.login

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.atproto.server.CreateAccountRequest
import com.atproto.server.CreateSessionRequest
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject
import sh.christian.ozone.api.ApiProvider
import sh.christian.ozone.api.Handle
import sh.christian.ozone.api.ServerRepository
import sh.christian.ozone.api.response.AtpResponse
import sh.christian.ozone.app.OzoneTemplate
import sh.christian.ozone.error.ErrorOutput
import sh.christian.ozone.error.ErrorPresenter
import sh.christian.ozone.error.ErrorProps
import sh.christian.ozone.error.toErrorProps
import sh.christian.ozone.login.auth.AuthInfo
import sh.christian.ozone.login.auth.Credentials
import sh.christian.ozone.login.auth.Server
import sh.christian.ozone.login.auth.ServerInfo
import sh.christian.ozone.util.toReadOnlyList
import software.ralf.app.platform.presenter.BaseModel
import software.ralf.app.platform.presenter.compose.ComposePresenter

@Inject
class LoginPresenter(
  private val serverRepository: ServerRepository,
  private val apiProvider: ApiProvider,
  private val errorPresenter: ErrorPresenter,
) : ComposePresenter<LoginPresenter.Input, OzoneTemplate> {
  @Composable
  override fun present(input: Input): OzoneTemplate {
    var mode by remember { mutableStateOf(LoginMode.SIGN_IN) }
    var email by remember(mode) { mutableStateOf("") }
    var username by remember(mode) { mutableStateOf("") }
    var password by remember(mode) { mutableStateOf("") }
    var inviteCode by remember(mode) { mutableStateOf("") }
    var error by remember { mutableStateOf<ErrorProps?>(null) }
    val scope = rememberCoroutineScope()
    val server by serverRepository.serverFlow().collectAsState(remember { serverRepository.server })
    var serverInfo by remember(server) { mutableStateOf<ServerInfo?>(null) }

    LaunchedEffect(server) {
      serverInfo = apiProvider.api.describeServer().maybeResponse()?.let { response ->
        ServerInfo(
          inviteCodeRequired = response.inviteCodeRequired ?: false,
          availableUserDomains = response.availableUserDomains.toReadOnlyList(),
          privacyPolicy = response.links?.privacyPolicy?.uri,
          termsOfService = response.links?.termsOfService?.uri,
        )
      }
    }

    val showInviteCode = mode == LoginMode.SIGN_UP && serverInfo?.inviteCodeRequired == true
    fun canLogin() = Handle.Regex.matches(username) && password.isNotEmpty() && when (mode) {
      LoginMode.SIGN_UP -> email.isNotEmpty() && (!showInviteCode || inviteCode.isNotEmpty())
      LoginMode.SIGN_IN -> true
    }

    fun login() {
      if (!canLogin()) return
      val credentials = Credentials(email, Handle(username), password, inviteCode)
      val loginMode = mode
      scope.launch {
        when (val result = signIn(loginMode, credentials)) {
          is AtpResponse.Success -> input.onLoggedIn(result.response)
          is AtpResponse.Failure -> error = result.toErrorProps(true)
            ?: ErrorProps("Oops.", "Something bad happened.", false)
        }
      }
    }

    val model = Model(
      mode = mode,
      onToggleMode = {
        mode = when (mode) {
          LoginMode.SIGN_UP -> LoginMode.SIGN_IN
          LoginMode.SIGN_IN -> LoginMode.SIGN_UP
        }
      },
      server = server,
      onChangeServer = { serverRepository.server = it },
      email = email,
      onEmailChange = { email = it },
      username = username,
      onUsernameChange = { username = it },
      password = password,
      onPasswordChange = { password = it },
      showInviteCode = showInviteCode,
      inviteCode = inviteCode,
      onInviteCodeChange = { inviteCode = it },
      canLogin = canLogin(),
      onLogin = ::login,
      onExit = input.onCanceled,
    )
    val errorProps = error ?: return OzoneTemplate.FullScreen(model)
    val modal = errorPresenter.present(
      ErrorPresenter.Input(errorProps) { output ->
        error = null
        if (output == ErrorOutput.Retry) login()
      }
    )
    return OzoneTemplate.Modal(model, modal)
  }

  private suspend fun signIn(mode: LoginMode, credentials: Credentials): AtpResponse<AuthInfo> {
    return when (mode) {
      LoginMode.SIGN_UP -> apiProvider.api.createAccount(
        CreateAccountRequest(
          email = credentials.email!!,
          handle = credentials.username,
          inviteCode = credentials.inviteCode,
          password = credentials.password,
          recoveryKey = null,
        )
      ).map { AuthInfo(it.accessJwt, it.refreshJwt, it.handle, it.did) }
      LoginMode.SIGN_IN -> apiProvider.api.createSession(
        CreateSessionRequest(credentials.username.handle, credentials.password)
      ).map { AuthInfo(it.accessJwt, it.refreshJwt, it.handle, it.did) }
    }
  }

  data class Input(
    val onLoggedIn: (AuthInfo) -> Unit,
    val onCanceled: () -> Unit,
  )

  data class Model(
    val mode: LoginMode,
    val onToggleMode: () -> Unit,
    val server: Server,
    val onChangeServer: (Server) -> Unit,
    val email: String,
    val onEmailChange: (String) -> Unit,
    val username: String,
    val onUsernameChange: (String) -> Unit,
    val password: String,
    val onPasswordChange: (String) -> Unit,
    val showInviteCode: Boolean,
    val inviteCode: String,
    val onInviteCodeChange: (String) -> Unit,
    val canLogin: Boolean,
    val onLogin: () -> Unit,
    val onExit: () -> Unit,
  ) : BaseModel {
    override fun toString(): String = "LoginPresenter.Model(mode=$mode, canLogin=$canLogin)"
  }
}

enum class LoginMode {
  SIGN_UP,
  SIGN_IN,
}
