package sh.christian.ozone.api.generator

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Verifies that space type declarations (`"type": "space"`) are accepted alongside the records they list, and that
 * they produce no generated code: they describe a space type for permission prompts and clients, not an API or model.
 */
class SpaceTypeGenerationTest {
  private val schemas = listOf(
    """
    {
      "lexicon": 1,
      "id": "com.example.forum",
      "defs": {
        "main": { "type": "space", "key": "any", "title": "Forum", "collections": ["com.example.thread"] }
      }
    }
    """.trimIndent(),
    """
    {
      "lexicon": 1,
      "id": "com.example.thread",
      "defs": {
        "main": {
          "type": "record",
          "key": "tid",
          "record": {
            "type": "object",
            "required": ["title"],
            "properties": { "title": { "type": "string" } }
          }
        }
      }
    }
    """.trimIndent(),
  )

  @Test
  fun `space type generates no code`() {
    val outputDirectory = Files.createTempDirectory("lexicons").toFile()
    val environment = LexiconProcessingEnvironment(
      allLexiconSchemaJsons = schemas,
      defaults = DefaultsConfiguration(
        generateUnknownsForSealedTypes = false,
        generateUnknownsForEnums = false,
        binaryDataType = BinaryDataType.ByteArray,
      ),
      outputDirectory = outputDirectory,
    )
    val classFileCreator = LexiconClassFileCreator(environment)
    val apiGenerator = LexiconApiGenerator(environment, configurations = emptyList())

    environment.forEach { schemaId ->
      val document = environment.loadDocument(schemaId)
      classFileCreator.createClassForLexicon(document)
      apiGenerator.processDocument(document)
    }

    val generatedFiles = outputDirectory.walk()
      .filter { it.isFile }
      .map { it.relativeTo(outputDirectory).invariantSeparatorsPath }
      .toSet()
    assertEquals(setOf("com/example/thread.kt"), generatedFiles)
  }
}
