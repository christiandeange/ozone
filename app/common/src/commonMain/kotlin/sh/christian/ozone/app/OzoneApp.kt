package sh.christian.ozone.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import software.ralf.app.platform.renderer.ComposeRendererFactory
import software.ralf.app.platform.renderer.renderCompose

@Composable
fun OzoneApp(runtime: OzoneRuntime) {
  val factory = remember(runtime) { ComposeRendererFactory(runtime) }
  val template by runtime.templates.collectAsState()
  factory.renderCompose(template)
}
