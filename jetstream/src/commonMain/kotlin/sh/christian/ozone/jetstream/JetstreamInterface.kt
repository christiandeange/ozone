package sh.christian.ozone.jetstream

import io.ktor.client.plugins.websocket.WebSocketException
import kotlinx.coroutines.flow.Flow
import network.bsky.jetstream.GetBlockQueryParams
import network.bsky.jetstream.GetSegmentQueryParams
import network.bsky.jetstream.GetZstdDictionaryQueryParams
import network.bsky.jetstream.ListSegmentsQueryParams
import network.bsky.jetstream.ListSegmentsResponse
import network.bsky.jetstream.PlanSnapshotRequest
import network.bsky.jetstream.PlanSnapshotResponse
import network.bsky.jetstream.SubscribeEventsMessage
import network.bsky.jetstream.SubscribeEventsQueryParams

interface JetstreamInterface {
  /**
   * Subscribe to Jetstream v2, including repository sync events and cursor notices.
   * Collecting the flow opens a new connection with fixed filters from [params].
   * To resume on the same instance, use the outer event sequence number as the inclusive cursor.
   *
   * A normal close or a server going away completes the flow. Server errors and abnormal
   * WebSocket closures throw [WebSocketException] after any buffered events are delivered.
   */
  suspend fun subscribeEvents(
    params: SubscribeEventsQueryParams = SubscribeEventsQueryParams(),
  ): Flow<SubscribeEventsMessage>

  /** Download a Zstd dictionary by ID, or the server's current dictionary if the ID is omitted. */
  suspend fun getZstdDictionary(
    params: GetZstdDictionaryQueryParams = GetZstdDictionaryQueryParams(),
  ): ByteArray

  /** List sealed archive segments. */
  suspend fun listSegments(
    params: ListSegmentsQueryParams = ListSegmentsQueryParams(),
  ): ListSegmentsResponse

  /** Plan a point-in-time archive snapshot. */
  suspend fun planSnapshot(
    request: PlanSnapshotRequest = PlanSnapshotRequest(),
  ): PlanSnapshotResponse

  /** Download a complete sealed archive segment. */
  suspend fun getSegment(
    params: GetSegmentQueryParams,
  ): ByteArray

  /** Download one zstd-compressed block from a sealed archive segment. */
  suspend fun getBlock(
    params: GetBlockQueryParams,
  ): ByteArray
}
