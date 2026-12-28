package sh.christian.ozone.home

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import sh.christian.ozone.home.SelectedHomeScreenTab.NOTIFICATIONS
import sh.christian.ozone.home.SelectedHomeScreenTab.SETTINGS
import sh.christian.ozone.home.SelectedHomeScreenTab.TIMELINE
import sh.christian.ozone.ui.compose.onBackPressed
import sh.christian.ozone.ui.compose.rememberSystemInsets
import software.ralf.app.platform.inject.ContributesRenderer
import software.ralf.app.platform.renderer.ComposeRenderer
import software.ralf.app.platform.renderer.Render

@ContributesRenderer
class HomeRenderer : ComposeRenderer<HomeModel>() {
  @Composable
  override fun Compose(model: HomeModel, modifier: Modifier) {
    val tabState = rememberSaveableStateHolder()
    Surface(modifier = modifier.onBackPressed(model.onExit)) {
      Scaffold(
        modifier = Modifier.padding(rememberSystemInsets()),
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
          NavigationBar(windowInsets = WindowInsets(0.dp)) {
            NavigationBarItem(
              selected = model.tab == TIMELINE,
              onClick = { model.onChangeTab(TIMELINE) },
              icon = { Icon(rememberVectorPainter(Icons.Default.Home), "Home") },
              label = { Text("Home") },
            )
            NavigationBarItem(
              selected = model.tab == NOTIFICATIONS,
              onClick = { model.onChangeTab(NOTIFICATIONS) },
              icon = {
                BadgedBox(
                  badge = {
                    if (model.unreadCount != null) {
                      Badge { Text(model.unreadCount) }
                    }
                  },
                  content = {
                    Icon(rememberVectorPainter(Icons.Default.Notifications), "Dings")
                  },
                )
              },
              label = { Text("Dings") },
            )
            NavigationBarItem(
              selected = model.tab == SETTINGS,
              onClick = { model.onChangeTab(SETTINGS) },
              icon = { Icon(rememberVectorPainter(Icons.Default.Settings), "Settings") },
              label = { Text("Settings") },
            )
          }
        },
      ) { contentPadding ->
        tabState.SaveableStateProvider(model.tab.name) {
          Render(model.content, Modifier.padding(contentPadding))
        }
      }
    }
  }
}
