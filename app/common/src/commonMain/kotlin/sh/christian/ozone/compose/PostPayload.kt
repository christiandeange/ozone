package sh.christian.ozone.compose

import sh.christian.ozone.api.Did
import sh.christian.ozone.api.Handle
import sh.christian.ozone.api.Uri
import sh.christian.ozone.model.LinkTarget
import sh.christian.ozone.model.TimelinePostLink
import sh.christian.ozone.util.ReadOnlyList
import sh.christian.ozone.util.byteOffsets
import sh.christian.ozone.util.toReadOnlyList

internal data class PostPayload(
  val authorDid: Did,
  val text: String,
  val links: ReadOnlyList<TimelinePostLink>,
)

private val handleRegex = Regex(
  "(^|\\s|\\()(@)([a-zA-Z0-9.-]+)(\\b)",
)
private val hashtagRegex = Regex(
  "(^|\\s|\\()(#)([a-zA-Z0-9]+)(\\b)",
)
private val hyperlinkRegex = Regex(
  "(^|\\s|\\()((https?://\\S+)|(([a-z][a-z0-9]*(\\.[a-z0-9]+)+)\\S*))",
  setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
)

internal fun String.postLinks(): ReadOnlyList<TimelinePostLink> {
  val byteOffsets = byteOffsets()
  val mentions = handleRegex.findAll(this)
    .filter { Handle.Regex.matches(it.groupValues[3]) }
    .map {
      TimelinePostLink(
        start = byteOffsets.indexOf(it.range.first),
        end = byteOffsets.indexOf(it.range.last + 1),
        target = LinkTarget.UserHandleMention(Handle(it.groupValues[3])),
      )
    }

  val hashtags = hashtagRegex.findAll(this)
    .map {
      TimelinePostLink(
        start = byteOffsets.indexOf(it.range.first),
        end = byteOffsets.indexOf(it.range.last + 1),
        target = LinkTarget.Hashtag(it.groupValues[3]),
      )
    }

  val hyperlinks = hyperlinkRegex.findAll(this)
    .map {
      var url = it.groupValues[2]
      if (!url.startsWith("http")) {
        url = "https://$url"
      }
      url = url.dropLastWhile { c -> c in ".,;!?" }
      if (url.endsWith(')') && '(' !in url) {
        url = url.dropLast(1)
      }

      TimelinePostLink(
        start = byteOffsets.indexOf(it.range.first),
        end = byteOffsets.indexOf(it.range.last + 1),
        target = LinkTarget.ExternalLink(Uri(url)),
      )
    }

  return (mentions + hashtags + hyperlinks).toReadOnlyList()
}
