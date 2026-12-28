package sh.christian.ozone.thread

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sh.christian.ozone.model.ThreadPost
import sh.christian.ozone.model.ThreadPost.ViewablePost
import sh.christian.ozone.timeline.components.ThreadPostItem
import sh.christian.ozone.timeline.components.TimelinePostItem
import sh.christian.ozone.timeline.components.feature.BlockedPostPost
import sh.christian.ozone.timeline.components.feature.InvisiblePostPost
import sh.christian.ozone.timeline.components.feature.UnknownPostPost
import sh.christian.ozone.ui.compose.AvatarImage
import sh.christian.ozone.ui.compose.onBackPressed
import sh.christian.ozone.ui.compose.rememberSystemInsets
import software.ralf.app.platform.inject.ContributesRenderer
import software.ralf.app.platform.renderer.ComposeRenderer

@ContributesRenderer
class ThreadRenderer : ComposeRenderer<ThreadPresenter.Model>() {
  @Composable
  override fun Compose(model: ThreadPresenter.Model, modifier: Modifier) {
    Surface(
      modifier = modifier
        .fillMaxSize()
        .onBackPressed(model.onExit),
    ) {
      Scaffold(
        modifier = Modifier.padding(rememberSystemInsets()),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
          TopAppBar(
            windowInsets = WindowInsets(0.dp),
            navigationIcon = {
              IconButton(onClick = model.onExit) {
                Icon(
                  painter = rememberVectorPainter(Icons.AutoMirrored.Filled.ArrowBack),
                  contentDescription = "Back",
                )
              }
            },
            title = { Text("Thread") },
            actions = {
              IconButton(onClick = model.onRefresh) {
                Icon(
                  painter = rememberVectorPainter(Icons.Default.Refresh),
                  contentDescription = "Refresh",
                )
              }
            }
          )
        },
      ) { contentPadding ->
        val state = rememberLazyListState()

        LazyColumn(
          modifier = Modifier.fillMaxSize().padding(contentPadding),
          state = state,
        ) {
          @OptIn(ExperimentalFoundationApi::class)
          stickyHeader {
            HorizontalDivider(thickness = Dp.Hairline)
          }

          itemsIndexed(model.parents) { i, parentPost ->
            key(parentPost) {
              Box {
                ConversationLinks(
                  drawAbove = i != 0,
                  drawBelow = true,
                )

                SmallThreadPostItem(model, parentPost)
              }
            }
          }

          item {
            key(model.post) {
              Box {
                ConversationLinks(
                  drawAbove = model.parents.isNotEmpty(),
                  drawBelow = false,
                )

                ThreadPostItem(
                  now = model.now,
                  post = model.post,
                  onOpenUser = model.onOpenUser,
                  onOpenImage = model.onOpenImage,
                  onOpenPost = model.onOpenPost,
                  onReplyToPost = { model.onReplyToPost(model.post) },
                )
              }
            }
          }

          items(model.replyThreads) { replies ->
            key(replies) {
              replies.forEachIndexed { i, replyPost ->
                Box {
                  ConversationLinks(
                    drawAbove = i != 0,
                    drawBelow = i != replies.lastIndex,
                  )

                  SmallThreadPostItem(model, replyPost)
                }
              }
            }
          }

          item {
            Spacer(Modifier.height(48.dp))
          }
        }

        LaunchedEffect(model.parents.size) {
          // Default scroll position to the highlighted post.
          state.scrollToItem(model.parents.size + 1)
        }
      }
    }
  }
}

@Composable
private fun BoxScope.ConversationLinks(
  drawAbove: Boolean,
  drawBelow: Boolean,
) {
  val thickness = remember { 2.dp }
  val sidePadding by remember {
    derivedStateOf { 40.dp - (thickness / 2) }
  }

  Column(
    modifier = Modifier
      .matchParentSize()
      .padding(horizontal = sidePadding),
  ) {
    Box(
      modifier = Modifier
        .height(40.dp)
        .background(if (drawAbove) MaterialTheme.colorScheme.outline else Color.Transparent)
        .width(thickness),
    )
    Box(
      modifier = Modifier
        .weight(1f)
        .background(if (drawBelow) MaterialTheme.colorScheme.outline else Color.Transparent)
        .width(thickness),
    )
  }
}

@Composable
private fun SmallThreadPostItem(model: ThreadPresenter.Model, post: ThreadPost) {
  when (post) {
    is ViewablePost -> {
      TimelinePostItem(
        now = model.now,
        post = post.post,
        onOpenPost = model.onOpenPost,
        onOpenUser = model.onOpenUser,
        onOpenImage = model.onOpenImage,
        onReplyToPost = { model.onReplyToPost(post.post) },
      )
    }
    is ThreadPost.NotFoundPost -> {
      ForbiddenPostItem {
        InvisiblePostPost(onClick = null)
      }
    }
    is ThreadPost.BlockedPost -> {
      ForbiddenPostItem {
        BlockedPostPost(onClick = null)
      }
    }
    is ThreadPost.UnknownPost -> {
      ForbiddenPostItem {
        UnknownPostPost(onClick = null)
      }
    }
  }
}

@Composable
private fun ForbiddenPostItem(content: @Composable () -> Unit) {
  Row(
    modifier = Modifier.padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    AvatarImage(
      modifier = Modifier.size(48.dp),
      avatarUrl = null,
      onClick = null,
      contentDescription = null,
      fallbackColor = MaterialTheme.colorScheme.outline,
    )

    Column(Modifier.weight(1f)) {
      content()
    }
  }
}
