package sh.christian.ozone.app

import software.ralf.app.platform.presenter.BaseModel
import software.ralf.app.platform.presenter.template.Template
import sh.christian.ozone.ui.compose.OpenImageAction

sealed interface OzoneTemplate : Template {
  val content: BaseModel

  data class FullScreen(override val content: BaseModel) : OzoneTemplate

  data class Modal(
    override val content: BaseModel,
    val modal: OzoneModalModel,
  ) : OzoneTemplate
}

interface OzoneModalModel : BaseModel {
  val onRequestDismiss: (() -> Unit)?
}

/** Full-screen image gallery presented above the current screen. */
data class ImageModalModel(
  val action: OpenImageAction,
  override val onRequestDismiss: (() -> Unit)?,
) : OzoneModalModel
