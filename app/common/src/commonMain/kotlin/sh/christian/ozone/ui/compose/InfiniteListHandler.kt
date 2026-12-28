package sh.christian.ozone.ui.compose

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filter

@Composable
fun InfiniteListHandler(
  state: LazyListState,
  buffer: Int = 10,
  onLoadMore: () -> Unit,
) {
  val currentOnLoadMore by rememberUpdatedState(onLoadMore)
  LaunchedEffect(state, buffer) {
    snapshotFlow {
      val layoutInfo = state.layoutInfo
      val lastVisibleItemIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
      lastVisibleItemIndex + 1 > layoutInfo.totalItemsCount - buffer
    }
      .filter { it }
      .collect { currentOnLoadMore() }
  }
}
