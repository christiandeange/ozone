package sh.christian.ozone.ui.compose

import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.composed
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics

fun Modifier.autofill(
  contentType: ContentType,
): Modifier = composed {
  semantics { this.contentType = contentType }
}
