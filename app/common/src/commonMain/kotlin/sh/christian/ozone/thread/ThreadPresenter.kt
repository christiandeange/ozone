package sh.christian.ozone.thread

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.bsky.feed.GetPostThreadQueryParams
import app.bsky.feed.GetPostThreadResponseThreadUnion.ThreadViewPost
import kotlin.math.min
import kotlin.time.Clock
import kotlinx.collections.immutable.persistentListOf
import me.tatarka.inject.annotations.Inject
import sh.christian.ozone.api.ApiProvider
import sh.christian.ozone.api.Did
import sh.christian.ozone.api.response.AtpResponse
import sh.christian.ozone.app.LoadingModel
import sh.christian.ozone.app.OzoneTemplate
import sh.christian.ozone.compose.PostReplyInfo
import sh.christian.ozone.compose.asReplyInfo
import sh.christian.ozone.error.ErrorOutput
import sh.christian.ozone.error.ErrorPresenter
import sh.christian.ozone.error.ErrorProps
import sh.christian.ozone.error.toErrorProps
import sh.christian.ozone.model.Moment
import sh.christian.ozone.model.Profile
import sh.christian.ozone.model.Thread
import sh.christian.ozone.model.ThreadPost
import sh.christian.ozone.model.ThreadPost.ViewablePost
import sh.christian.ozone.model.TimelinePost
import sh.christian.ozone.model.hasInteractions
import sh.christian.ozone.model.toThread
import sh.christian.ozone.ui.compose.OpenImageAction
import sh.christian.ozone.user.UserReference
import sh.christian.ozone.util.ReadOnlyList
import sh.christian.ozone.util.mapImmutable
import sh.christian.ozone.util.toReadOnlyList
import software.ralf.app.platform.presenter.BaseModel
import software.ralf.app.platform.presenter.compose.ComposePresenter

@Inject
class ThreadPresenter(
  private val clock: Clock,
  private val apiProvider: ApiProvider,
  private val errorPresenter: ErrorPresenter,
) : ComposePresenter<ThreadPresenter.Input, OzoneTemplate> {
  @Composable
  override fun present(input: Input): OzoneTemplate {
    var thread by remember(input.props.uri) {
      mutableStateOf(input.props.originalPost?.let { Thread(it, persistentListOf(), persistentListOf()) })
    }
    var error by remember(input.props.uri) { mutableStateOf<ErrorProps?>(null) }
    var refreshVersion by remember(input.props.uri) { mutableStateOf(0) }

    suspend fun refresh() {
      when (val response = apiProvider.api.getPostThread(GetPostThreadQueryParams(input.props.uri))) {
        is AtpResponse.Success -> {
          thread = (response.response.thread as? ThreadViewPost)?.value?.toThread()
          if (thread == null) error = ErrorProps("Oops.", "Could not load thread.", false)
        }
        is AtpResponse.Failure -> error = response.toErrorProps(true)
          ?: ErrorProps("Oops.", "Could not load thread.", true)
      }
    }

    LaunchedEffect(input.props.uri, refreshVersion) { refresh() }
    val loadedThread = thread ?: return OzoneTemplate.FullScreen(LoadingModel("Loading thread…"))
    val model = Model(
      now = Moment(clock.now()),
      post = loadedThread.post,
      parents = loadedThread.parents,
      replyThreads = remember(loadedThread) {
        val authors = loadedThread.parents.viewable().map { it.post.author } + loadedThread.post.author
        loadedThread.replies.mapImmutable { it.withInterestingReplies(authors).toReadOnlyList() }
      },
      onExit = input.onExit,
      onRefresh = {
        thread = null
        refreshVersion++
      },
      onOpenPost = input.onOpenPost,
      onOpenUser = input.onOpenUser,
      onOpenImage = input.onOpenImage,
      onReplyToPost = { input.onReplyToPost(it.asReplyInfo()) },
    )
    val errorProps = error ?: return OzoneTemplate.FullScreen(model)
    return OzoneTemplate.Modal(
      content = model,
      modal = errorPresenter.present(ErrorPresenter.Input(errorProps) { output ->
        when (output) {
          ErrorOutput.Dismiss -> error = null
          ErrorOutput.Retry -> {
            error = null
            thread = null
            refreshVersion++
          }
        }
      }),
    )
  }

  data class Input(
    val props: ThreadProps,
    val onExit: () -> Unit,
    val onOpenPost: (ThreadProps) -> Unit,
    val onOpenUser: (UserReference) -> Unit,
    val onOpenImage: (OpenImageAction) -> Unit,
    val onReplyToPost: (PostReplyInfo) -> Unit,
  )

  data class Model(
    val now: Moment,
    val post: TimelinePost,
    val parents: ReadOnlyList<ThreadPost>,
    val replyThreads: ReadOnlyList<ReadOnlyList<ThreadPost>>,
    val onExit: () -> Unit,
    val onRefresh: () -> Unit,
    val onOpenPost: (ThreadProps) -> Unit,
    val onOpenUser: (UserReference) -> Unit,
    val onOpenImage: (OpenImageAction) -> Unit,
    val onReplyToPost: (TimelinePost) -> Unit,
  ) : BaseModel
}

private fun ThreadPost.withInterestingReplies(ops: Collection<Profile>): List<ThreadPost> {
  val conversation: Set<Did?> = buildSet {
    addAll(ops.map { it.did })
    when (this@withInterestingReplies) {
      is ViewablePost -> add(post.author.did)
      is ThreadPost.NotFoundPost,
      is ThreadPost.BlockedPost,
      is ThreadPost.UnknownPost -> Unit
    }
  }

  return generateSequence(this@withInterestingReplies) { post ->
    when (post) {
      is ViewablePost -> {
        val viewableReplies = post.replies.viewable()
        viewableReplies.firstOrNull { replyPost -> replyPost.post.author.did in conversation }
          ?: viewableReplies.firstOrNull { replyPost -> replyPost.post.hasInteractions() }
      }
      is ThreadPost.NotFoundPost,
      is ThreadPost.BlockedPost,
      is ThreadPost.UnknownPost -> null
    }
  }.toList().let { replyThread ->
    if (replyThread.viewable().all { it.post.author.did in conversation }) {
      replyThread.subList(0, min(replyThread.count(), 3))
    } else {
      replyThread
    }
  }
}

private fun List<ThreadPost>.viewable(): List<ViewablePost> =
  filterIsInstance<ViewablePost>()
