package sh.christian.ozone.jetstream

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import network.bsky.jetstream.SubscribeEventsMessage

@Serializable
internal sealed interface EventFrame {

  @Serializable
  @SerialName("message")
  data class Message(
    val payload: SubscribeEventsMessage,
  ) : EventFrame

  @Serializable
  @SerialName("error")
  data class Error(
    val error: String,
    val message: String? = null,
  ) : EventFrame
}
