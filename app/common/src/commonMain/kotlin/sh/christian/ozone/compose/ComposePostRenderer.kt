package sh.christian.ozone.compose

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import sh.christian.ozone.timeline.components.PostReplyLine
import sh.christian.ozone.timeline.components.formatTextPost
import sh.christian.ozone.ui.compose.AvatarImage
import sh.christian.ozone.ui.compose.onBackPressed
import sh.christian.ozone.ui.compose.rememberSystemInsets
import sh.christian.ozone.util.color
import software.ralf.app.platform.inject.ContributesRenderer
import software.ralf.app.platform.renderer.ComposeRenderer
import kotlin.math.min
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.lerp as lerpDp

@ContributesRenderer
class ComposePostRenderer : ComposeRenderer<ComposePostPresenter.Model>() {
  @Composable
  override fun Compose(model: ComposePostPresenter.Model, modifier: Modifier) {
    Surface(modifier.onBackPressed(model.onExit)) {
      Scaffold(
        modifier = Modifier
          .fillMaxSize()
          .padding(rememberSystemInsets()),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
          TopAppBar(
            windowInsets = WindowInsets(0.dp),
            navigationIcon = {
              IconButton(onClick = model.onExit) {
                Icon(
                  painter = rememberVectorPainter(Icons.Default.Close),
                  contentDescription = "Cancel",
                )
              }
            },
            title = {},
            actions = {
              OutlinedButton(
                modifier = Modifier.padding(end = 8.dp),
                enabled = model.canPost,
                onClick = model.onPost,
              ) {
                Text("Post")
              }
            },
          )
        },
      ) { contentPadding ->
        Row(
          modifier = Modifier.padding(contentPadding).padding(16.dp),
          horizontalArrangement = spacedBy(16.dp),
        ) {
          AvatarImage(
            modifier = Modifier.size(48.dp),
            avatarUrl = model.profile.avatar,
            contentDescription = model.profile.displayName ?: model.profile.handle.handle,
            fallbackColor = model.profile.handle.color(),
          )

          Column {
            PostReplyLine(
              modifier = Modifier.padding(bottom = 8.dp),
              replyingTo = model.replyingTo,
              onOpenUser = { },
            )

            val textFieldFocusRequester = remember { FocusRequester() }

            BasicTextField(
              modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .focusRequester(textFieldFocusRequester),
              value = model.text,
              onValueChange = model.onTextChange,
              visualTransformation = { input ->
                TransformedText(formatTextPost(input.text, input.text.postLinks()), OffsetMapping.Identity)
              },
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current),
              keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Send,
              ),
              keyboardActions = KeyboardActions { model.onPost() },
            )

            LaunchedEffect(Unit) {
              textFieldFocusRequester.requestFocus()
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
              horizontalArrangement = spacedBy(16.dp, Alignment.End),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val unboundedProgress = model.characterCount / model.characterLimit.toFloat()

              Text(
                modifier = Modifier.padding(top = 12.dp),
                textAlign = TextAlign.Right,
                text = (model.characterLimit - model.characterCount).toString(),
              )

              val progress = min(1f, unboundedProgress)
              val easing = remember { CubicBezierEasing(.42f, 0f, 1f, 0.58f) }

              CircularProgressIndicator(
                modifier = Modifier.height(24.dp),
                progress = { progress },
                strokeWidth = lerpDp(
                  start = 8.dp,
                  stop = 24.dp,
                  fraction = ((unboundedProgress - 1) * 4).coerceIn(0f, 1f),
                ),
                color = lerpColor(
                  start = MaterialTheme.colorScheme.primary,
                  stop = Color.Red,
                  fraction = easing.transform(progress),
                )
              )
            }
          }
        }
      }
    }
  }
}
