package sh.christian.ozone.home

import software.ralf.app.platform.presenter.BaseModel

data class HomeModel(
  val content: BaseModel,
  val unreadCount: String?,
  val tab: SelectedHomeScreenTab,
  val onChangeTab: (SelectedHomeScreenTab) -> Unit,
  val onExit: () -> Unit,
) : BaseModel

enum class SelectedHomeScreenTab {
  TIMELINE,
  NOTIFICATIONS,
  SETTINGS,
}
