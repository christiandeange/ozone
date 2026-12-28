package sh.christian.ozone.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import sh.christian.ozone.compose.ComposePostScreen
import sh.christian.ozone.login.LoginScreen
import sh.christian.ozone.profile.ProfileScreen
import sh.christian.ozone.thread.ThreadScreen
import sh.christian.ozone.ui.renderer.ScreenModel
import software.ralf.app.platform.inject.ContributesRenderer
import software.ralf.app.platform.renderer.ComposeRenderer

abstract class ScreenRenderer<ModelT : ScreenModel> : ComposeRenderer<ModelT>() {
  @Composable
  final override fun Compose(model: ModelT, modifier: Modifier) = model.Content()
}

@ContributesRenderer class LoginScreenRenderer : ScreenRenderer<LoginScreen>()
@ContributesRenderer class ProfileScreenRenderer : ScreenRenderer<ProfileScreen>()
@ContributesRenderer class ThreadScreenRenderer : ScreenRenderer<ThreadScreen>()
@ContributesRenderer class ComposePostScreenRenderer : ScreenRenderer<ComposePostScreen>()
