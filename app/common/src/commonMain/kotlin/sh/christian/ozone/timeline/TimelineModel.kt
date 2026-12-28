package sh.christian.ozone.timeline

import sh.christian.ozone.model.Moment
import sh.christian.ozone.model.Profile
import sh.christian.ozone.model.TimelinePost
import sh.christian.ozone.thread.ThreadProps
import sh.christian.ozone.ui.compose.OpenImageAction
import sh.christian.ozone.user.UserReference
import sh.christian.ozone.util.ReadOnlyList
import software.ralf.app.platform.presenter.BaseModel

data class TimelineModel(
  val now: Moment,
  val profile: Profile?,
  val timeline: ReadOnlyList<TimelinePost>,
  val showRefreshPrompt: Boolean,
  val showComposePostButton: Boolean,
  val onRefresh: () -> Unit,
  val onLoadMore: () -> Unit,
  val onComposePost: () -> Unit,
  val onOpenPost: (ThreadProps) -> Unit,
  val onOpenUser: (UserReference) -> Unit,
  val onOpenImage: (OpenImageAction) -> Unit,
  val onReplyToPost: (TimelinePost) -> Unit,
  val onExit: () -> Unit,
) : BaseModel
