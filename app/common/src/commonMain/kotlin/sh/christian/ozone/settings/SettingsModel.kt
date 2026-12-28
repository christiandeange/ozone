package sh.christian.ozone.settings

import software.ralf.app.platform.presenter.BaseModel

data class SettingsModel(
  val onExit: () -> Unit,
  val onSignOut: () -> Unit,
) : BaseModel
