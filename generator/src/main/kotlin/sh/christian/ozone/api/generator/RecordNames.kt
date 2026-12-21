package sh.christian.ozone.api.generator

import com.squareup.kotlinpoet.TypeAliasSpec
import com.squareup.kotlinpoet.TypeSpec
import sh.christian.ozone.api.generator.builder.capitalized
import sh.christian.ozone.api.lexicon.LexiconRecord

internal class RecordNames(
  val types: Map<String, String> = emptyMap(),
  val files: Map<String, String> = emptyMap(),
)

private data class NameClaim(
  val name: String,
  val schemaId: String,
  val isRecord: Boolean,
)

internal fun resolveRecordNames(environment: LexiconProcessingEnvironment): RecordNames {
  val typeOverrides = mutableMapOf<String, String>()
  val fileOverrides = mutableMapOf<String, String>()
  val generator = LexiconClassFileCreator(environment)
  val packages = environment.groupBy { it.substringBeforeLast('.') }

  for (ids in packages.values) {
    val types = mutableListOf<NameClaim>()
    val files = mutableListOf<NameClaim>()

    // Inspect the original output before allocating names, including helper types and type aliases.
    for (id in ids) {
      val document = environment.loadDocument(id)
      generator.forEachFile(document) { definition, file ->
        val isRecord = definition is LexiconRecord
        files += NameClaim(file.name, id, isRecord)
        for (member in file.members) {
          val name = when (member) {
            is TypeSpec -> member.name!!
            is TypeAliasSpec -> member.name
            else -> continue
          }
          types += NameClaim(name, id, isRecord && name == file.name.capitalized())
        }
      }
    }

    typeOverrides += allocateRecordNames(types, "type") { it }
    fileOverrides += allocateRecordNames(files, "filename") { it.lowercase() }
  }
  return RecordNames(typeOverrides, fileOverrides)
}

private fun allocateRecordNames(
  claims: List<NameClaim>,
  kind: String,
  key: (String) -> String,
): Map<String, String> = buildMap {
  val byName = claims.groupBy { key(it.name) }
  val occupied = byName.keys.toMutableSet()
  for ((name, owners) in byName.toSortedMap()) {
    // No conflicts
    if (owners.size == 1) continue

    require(owners.size == 2) {
      // Multiple conflicts for the same record name just fail outright.
      "Generated $kind '$name' has ${owners.size} declarations in " +
          "${owners.map { it.schemaId }.sorted().joinToString()}."
    }

    val record = owners.filter { it.isRecord }.maxByOrNull { it.schemaId } ?: continue
    val fallback = record.name + "Record"
    require(occupied.add(key(fallback))) {
      "Cannot generate $kind for ${record.schemaId}: " +
          "both '${record.name}' and '$fallback' are already in use."
    }

    put(record.schemaId, fallback)
  }
}
