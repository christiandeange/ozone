package sh.christian.ozone.app

import kotlinx.collections.immutable.ImmutableList
import software.ralf.app.platform.presenter.BaseModel

/** Entries in navigation order, with only the top entry's content exposed to the UI. */
data class BackStackModel(
  val entryIds: ImmutableList<String>,
  val content: BaseModel,
) : BaseModel
