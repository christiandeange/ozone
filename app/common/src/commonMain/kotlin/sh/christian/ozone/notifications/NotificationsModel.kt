package sh.christian.ozone.notifications

import sh.christian.ozone.model.Moment
import sh.christian.ozone.model.Notification
import sh.christian.ozone.model.TimelinePost
import sh.christian.ozone.thread.ThreadProps
import sh.christian.ozone.ui.compose.OpenImageAction
import sh.christian.ozone.user.UserReference
import sh.christian.ozone.util.ReadOnlyList
import software.ralf.app.platform.presenter.BaseModel

data class NotificationsModel(
  val now: Moment,
  val notifications: ReadOnlyList<Notification>,
  val onLoadMore: () -> Unit,
  val onExit: () -> Unit,
  val onOpenPost: (ThreadProps) -> Unit,
  val onOpenUser: (UserReference) -> Unit,
  val onOpenImage: (OpenImageAction) -> Unit,
  val onReplyToPost: (TimelinePost) -> Unit,
) : BaseModel
