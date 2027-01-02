package sh.christian.ozone.api.generator

import com.squareup.kotlinpoet.ClassName
import kotlin.properties.ReadOnlyProperty

object TypeNames {
  val AtIdentifier by classOfPackage("sh.christian.ozone.api")
  val AtUri by classOfPackage("sh.christian.ozone.api")
  val AtpEnum by classOfPackage("sh.christian.ozone.api.model")
  val AtpResponse by classOfPackage("sh.christian.ozone.api.response")
  val Blob by classOfPackage("sh.christian.ozone.api.model")
  val Cid by classOfPackage("sh.christian.ozone.api")
  val Contextual by classOfPackage("kotlinx.serialization")
  val Deprecated by classOfPackage("kotlin")
  val Did by classOfPackage("sh.christian.ozone.api")
  val Flow by classOfPackage("kotlinx.coroutines.flow")
  val Handle by classOfPackage("sh.christian.ozone.api")
  val HttpClient by classOfPackage("io.ktor.client")
  val JsonContent by classOfPackage("sh.christian.ozone.api.model")
  val KClass by classOfPackage("kotlin.reflect")
  val KSerializer by classOfPackage("kotlinx.serialization")
  val Language by classOfPackage("sh.christian.ozone.api")
  val Nsid by classOfPackage("sh.christian.ozone.api")
  val PermissionResource by classOfPackage("sh.christian.ozone.api.model.permissions")
  val PermissionSet by classOfPackage("sh.christian.ozone.api.model.permissions")
  val RepoPermission by classOfPackage("sh.christian.ozone.api.model.permissions")
  val Result by classOfPackage("kotlin")
  val RpcPermission by classOfPackage("sh.christian.ozone.api.model.permissions")
  val RKey by classOfPackage("sh.christian.ozone.api")
  val SerialName by classOfPackage("kotlinx.serialization")
  val Serializable by classOfPackage("kotlinx.serialization")
  val SerializersModule by classOfPackage("kotlinx.serialization.modules")
  val SpaceRef by classOfPackage("sh.christian.ozone.api")
  val Suppress by classOfPackage("kotlin")
  val Tid by classOfPackage("sh.christian.ozone.api")
  val Timestamp by classOfPackage("sh.christian.ozone.api.model")
  val Uri by classOfPackage("sh.christian.ozone.api")
}

private fun classOfPackage(packageName: String): ReadOnlyProperty<Any?, ClassName> {
  return ReadOnlyProperty { _, property -> ClassName(packageName, property.name) }
}
