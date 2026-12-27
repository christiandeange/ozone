package sh.christian.ozone.timeline.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation.Clickable
import androidx.compose.ui.text.LinkAnnotation.Url
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import sh.christian.ozone.model.LinkTarget
import sh.christian.ozone.model.TimelinePost
import sh.christian.ozone.model.TimelinePostFeature.ExternalFeature
import sh.christian.ozone.model.TimelinePostLink
import sh.christian.ozone.user.UserDid
import sh.christian.ozone.user.UserHandle
import sh.christian.ozone.user.UserReference
import sh.christian.ozone.util.byteOffsets

@Composable
internal fun PostText(
  post: TimelinePost,
  onOpenUser: (UserReference) -> Unit,
) {
  val maybeExternalLink = (post.feature as? ExternalFeature)?.uri?.uri
  val text = post.text.removeSuffix(maybeExternalLink.orEmpty()).trim()

  if (text.isBlank()) {
    Spacer(Modifier.height(0.dp))
  } else {
    val postText = remember(text, post.textLinks, onOpenUser) {
      formatTextPost(text, post.textLinks, onOpenUser)
    }
    BasicText(
      text = postText,
      style = LocalTextStyle.current.copy(color = LocalContentColor.current),
    )
  }
}

fun formatTextPost(
  text: String,
  textLinks: List<TimelinePostLink>,
  onOpenUser: ((UserReference) -> Unit)? = null,
): AnnotatedString {
  return buildAnnotatedString {
    append(text)

    val byteOffsets = text.byteOffsets()
    textLinks.forEach { link ->
      if (link.start < byteOffsets.size && link.end < byteOffsets.size) {
        val start = byteOffsets[link.start]
        val end = byteOffsets[link.end]

        addStyle(
          style = SpanStyle(color = Color(0xFF3B62FF)),
          start = start,
          end = end,
        )

        when (val target = link.target) {
          is LinkTarget.ExternalLink -> {
            addLink(Url(target.uri.uri), start, end)
          }
          is LinkTarget.Hashtag -> {
            // TODO handle hashtag click
            addStringAnnotation("hashtag", target.tag, start, end)
          }
          is LinkTarget.UserDidMention -> if (onOpenUser != null) {
            addLink(Clickable(target.did.did) { onOpenUser(UserDid(target.did)) }, start, end)
          }
          is LinkTarget.UserHandleMention -> if (onOpenUser != null) {
            addLink(Clickable(target.handle.handle) { onOpenUser(UserHandle(target.handle)) }, start, end)
          }
        }
      }
    }
  }
}
