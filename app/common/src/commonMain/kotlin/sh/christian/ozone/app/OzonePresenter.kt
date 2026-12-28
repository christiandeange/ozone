package sh.christian.ozone.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject
import sh.christian.ozone.api.ApiProvider
import sh.christian.ozone.compose.ComposePostPresenter
import sh.christian.ozone.compose.ComposePostProps
import sh.christian.ozone.compose.asReplyInfo
import sh.christian.ozone.home.HomeModel
import sh.christian.ozone.home.SelectedHomeScreenTab
import sh.christian.ozone.login.LoginPresenter
import sh.christian.ozone.login.LoginRepository
import sh.christian.ozone.model.Moment
import sh.christian.ozone.notifications.NotificationsModel
import sh.christian.ozone.notifications.NotificationsRepository
import sh.christian.ozone.profile.ProfilePresenter
import sh.christian.ozone.profile.ProfileProps
import sh.christian.ozone.settings.SettingsModel
import sh.christian.ozone.thread.ThreadPresenter
import sh.christian.ozone.thread.ThreadProps
import sh.christian.ozone.timeline.TimelineModel
import sh.christian.ozone.timeline.TimelineRepository
import sh.christian.ozone.ui.compose.OpenImageAction
import sh.christian.ozone.user.MyProfileRepository
import sh.christian.ozone.util.mapImmutable
import software.ralf.app.platform.presenter.compose.ComposePresenter

/** The root presenter owns the explicit in-app navigation stack. */
@Inject
class OzonePresenter(
  private val loginRepository: LoginRepository,
  private val apiProvider: ApiProvider,
  private val loginPresenter: LoginPresenter,
  private val timelineRepository: TimelineRepository,
  private val notificationsRepository: NotificationsRepository,
  private val myProfileRepository: MyProfileRepository,
  private val profilePresenter: ProfilePresenter,
  private val threadPresenter: ThreadPresenter,
  private val composePostPresenter: ComposePostPresenter,
  private val clock: Clock,
) : ComposePresenter<Unit, OzoneTemplate> {
  @Composable
  override fun present(input: Unit): OzoneTemplate {
    val auth by loginRepository.authFlow().collectAsState(loginRepository.auth)
    val account = auth?.did ?: return loginPresenter.present(
      LoginPresenter.Input(
        onLoggedIn = { loginRepository.auth = it },
        onCanceled = {},
      )
    )
    return key(account) { presentBackStack() }
  }

  @Composable
  private fun presentBackStack(): OzoneTemplate {
    var entries by remember { mutableStateOf(listOf(BackStackEntry(AppDestination.Home))) }
    var imageModal by remember { mutableStateOf<ImageModalModel?>(null) }
    fun push(route: AppDestination) {
      entries = entries + BackStackEntry(route)
    }
    fun pop() {
      if (entries.size > 1) entries = entries.dropLast(1)
    }
    fun openImage(action: OpenImageAction) {
      imageModal = ImageModalModel(action) { imageModal = null }
    }

    // Keep each presenter's loaded data and effects alive for as long as its entry exists.
    val stack = entries
    val current = stack.map { entry ->
      key(entry.id) {
        presentDestination(entry.destination, ::push, ::pop, ::openImage)
      }
    }.last()
    val content = BackStackModel(
      entryIds = remember(stack) { stack.mapImmutable { it.id } },
      content = current.content,
    )
    val modal = imageModal ?: (current as? OzoneTemplate.Modal)?.modal
    return if (modal == null) OzoneTemplate.FullScreen(content) else OzoneTemplate.Modal(content, modal)
  }

  @Composable
  private fun presentDestination(
    route: AppDestination,
    push: (AppDestination) -> Unit,
    pop: () -> Unit,
    onOpenImage: (OpenImageAction) -> Unit,
  ): OzoneTemplate {
    return when (route) {
      AppDestination.Home -> presentHome(
        onProfile = { push(AppDestination.Profile(it)) },
        onThread = { push(AppDestination.Thread(it)) },
        onCompose = { push(AppDestination.Compose(it)) },
        onOpenImage = onOpenImage,
      )
      is AppDestination.Profile -> profilePresenter.present(
        ProfilePresenter.Input(
          props = route.props,
          onExit = pop,
          onOpenPost = { push(AppDestination.Thread(it)) },
          onOpenUser = { push(AppDestination.Profile(ProfileProps(it))) },
          onOpenImage = onOpenImage,
          onReplyToPost = { push(AppDestination.Compose(ComposePostProps(it))) },
        )
      )
      is AppDestination.Thread -> threadPresenter.present(
        ThreadPresenter.Input(
          props = route.props,
          onExit = pop,
          onOpenPost = { push(AppDestination.Thread(it)) },
          onOpenUser = { push(AppDestination.Profile(ProfileProps(it))) },
          onOpenImage = onOpenImage,
          onReplyToPost = { push(AppDestination.Compose(ComposePostProps(it))) },
        )
      )
      is AppDestination.Compose -> composePostPresenter.present(
        ComposePostPresenter.Input(
          props = route.props,
          onExit = pop,
          onCreated = pop,
        )
      )
    }
  }

  @Composable
  private fun presentHome(
    onProfile: (ProfileProps) -> Unit,
    onThread: (ThreadProps) -> Unit,
    onCompose: (ComposePostProps) -> Unit,
    onOpenImage: (OpenImageAction) -> Unit,
  ): OzoneTemplate {
    var tab by remember { mutableStateOf(SelectedHomeScreenTab.TIMELINE) }
    val scope = rememberCoroutineScope()
    val profile by myProfileRepository.me().collectAsState()
    val timeline by timelineRepository.timeline.collectAsState()
    val notifications by notificationsRepository.notifications.collectAsState()
    val unread by notificationsRepository.unreadCount.collectAsState(0)

    val child = when (tab) {
      SelectedHomeScreenTab.TIMELINE -> TimelineModel(
        now = Moment(clock.now()),
        profile = profile,
        timeline = timeline?.posts ?: persistentListOf(),
        showRefreshPrompt = false,
        showComposePostButton = true,
        onRefresh = { scope.launch { timelineRepository.refresh() } },
        onLoadMore = { scope.launch { timelineRepository.loadMore() } },
        onComposePost = { onCompose(ComposePostProps()) },
        onOpenPost = onThread,
        onOpenUser = { user -> onProfile(ProfileProps(user, profile?.takeIf { myProfileRepository.isMe(user) })) },
        onOpenImage = onOpenImage,
        onReplyToPost = { onCompose(ComposePostProps(it.asReplyInfo())) },
        onExit = {},
      )
      SelectedHomeScreenTab.NOTIFICATIONS -> NotificationsModel(
        now = Moment(clock.now()),
        notifications = notifications.list,
        onLoadMore = { scope.launch { notificationsRepository.loadMore() } },
        onExit = {},
        onOpenPost = onThread,
        onOpenUser = { onProfile(ProfileProps(it)) },
        onOpenImage = onOpenImage,
        onReplyToPost = { onCompose(ComposePostProps(it.asReplyInfo())) },
      )
      SelectedHomeScreenTab.SETTINGS -> SettingsModel(
        onExit = {},
        onSignOut = apiProvider::signOut,
      )
    }
    return OzoneTemplate.FullScreen(
      HomeModel(
        content = child,
        unreadCount = unread.takeIf { it > 0 }?.toString(),
        tab = tab,
        onChangeTab = { tab = it },
        onExit = {},
      )
    )
  }
}

private class BackStackEntry(val destination: AppDestination) {
  val id = Uuid.random().toString()
}

private sealed interface AppDestination {
  data object Home : AppDestination
  data class Profile(val props: ProfileProps) : AppDestination
  data class Thread(val props: ThreadProps) : AppDestination
  data class Compose(val props: ComposePostProps) : AppDestination
}
