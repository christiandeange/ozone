package sh.christian.ozone.jetstream

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.plus
import sh.christian.ozone.BlueskyJson
import kotlin.io.encoding.Base64

/**
 * JSON configuration for Jetstream data streams.
 */
internal val JetstreamJson = Json(BlueskyJson) {
  serializersModule = BlueskyJson.serializersModule + SerializersModule {
    contextual(ByteArray::class, BytesSerializer)
  }
}

// The relay sends sync blocks as raw bytes in CBOR. Jetstream wraps them in a JSON $bytes object.
private object BytesSerializer : KSerializer<ByteArray> {
  @Serializable
  private class Bytes(@SerialName("\$bytes") val data: String)

  private val base64 = Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

  override val descriptor = Bytes.serializer().descriptor

  override fun deserialize(decoder: Decoder): ByteArray =
    base64.decode(decoder.decodeSerializableValue(Bytes.serializer()).data)

  override fun serialize(encoder: Encoder, value: ByteArray) {
    encoder.encodeSerializableValue(Bytes.serializer(), Bytes(base64.encode(value)))
  }
}
