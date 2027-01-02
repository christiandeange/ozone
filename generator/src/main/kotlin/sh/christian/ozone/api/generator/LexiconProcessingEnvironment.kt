package sh.christian.ozone.api.generator

import sh.christian.ozone.api.generator.builder.parseLexiconRef
import sh.christian.ozone.api.lexicon.LexiconDocument
import sh.christian.ozone.api.lexicon.LexiconSingleReference
import sh.christian.ozone.api.lexicon.LexiconUserType
import sh.christian.ozone.api.lexicon.parseDocument
import sh.christian.ozone.api.lexicon.parseDocumentMetadata
import java.io.File

class LexiconProcessingEnvironment(
  allLexiconSchemaJsons: List<String>,
  val defaults: DefaultsConfiguration,
  val outputDirectory: File,
  referenceSchemaJsons: List<String> = emptyList(),
) : Iterable<String> {
  private val schemasById: Map<String, String>
  private val referenceSchemasById: Map<String, String>
  private val schemaCache = mutableMapOf<String, LexiconDocument>()

  internal var recordNames: RecordNames = RecordNames()
    private set

  init {
    schemasById = allLexiconSchemaJsons.associateBy { parseDocumentMetadata(it).id }
    referenceSchemasById = referenceSchemaJsons.associateBy { parseDocumentMetadata(it).id }
    recordNames = resolveRecordNames(this)
  }

  fun loadDocument(schemaId: String): LexiconDocument {
    return schemaCache.getOrPut(schemaId) {
      val schema = requireNotNull(schemasById[schemaId] ?: referenceSchemasById[schemaId]) {
        "Failed to locate schema '${schemaId}'"
      }
      parseDocument(schema)
    }
  }

  fun loadReferenceDocument(
    source: LexiconDocument,
    reference: LexiconSingleReference,
  ): LexiconDocument {
    val (lexiconId, _) = reference.ref.parseLexiconRef(source)

    return if (lexiconId.isEmpty()) {
      source
    } else {
      loadDocument(lexiconId)
    }
  }

  fun loadReference(
    source: LexiconDocument,
    reference: LexiconSingleReference,
  ): LexiconUserType {
    val (lexiconId, objectRef) = reference.ref.parseLexiconRef(source)

    val lexiconDocument = if (lexiconId.isEmpty()) {
      source
    } else {
      loadDocument(lexiconId)
    }

    return lexiconDocument.defs[objectRef]!!
  }

  override fun iterator(): Iterator<String> = schemasById.keys.iterator()
}
