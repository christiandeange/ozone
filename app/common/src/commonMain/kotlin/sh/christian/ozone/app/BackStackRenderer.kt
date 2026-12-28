package sh.christian.ozone.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import software.ralf.app.platform.inject.ContributesRenderer
import software.ralf.app.platform.renderer.ComposeRenderer
import software.ralf.app.platform.renderer.Render

@ContributesRenderer
class BackStackRenderer : ComposeRenderer<BackStackModel>() {
  @Composable
  override fun Compose(model: BackStackModel, modifier: Modifier) {
    val activeId = model.entryIds.last()
    for (id in model.entryIds) {
      key(id) {
        // The holder survives covering this entry and leaves composition when it is popped.
        val state = rememberSaveableStateHolder()
        if (id == activeId) {
          state.SaveableStateProvider(id) { Render(model.content, modifier) }
        }
      }
    }
  }
}
