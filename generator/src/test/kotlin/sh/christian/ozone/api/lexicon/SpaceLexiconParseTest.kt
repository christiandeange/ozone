package sh.christian.ozone.api.lexicon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class SpaceLexiconParseTest {
  @Test
  fun `space type definition parses`() {
    val document = parseDocument(
      """
      {
        "lexicon": 1,
        "id": "com.example.forum",
        "defs": {
          "main": {
            "type": "space",
            "key": "any",
            "title": "Forum",
            "title:lang": { "es": "Foro" },
            "description": "A discussion forum",
            "collections": ["com.example.thread", "com.example.reply"]
          }
        }
      }
      """.trimIndent()
    )

    val space = assertIs<LexiconSpace>(document.defs["main"])
    assertEquals("any", space.key)
    assertEquals("Forum", space.title)
    assertEquals(mapOf("es" to "Foro"), space.titleLang)
    assertEquals("A discussion forum", space.description)
    assertEquals(listOf("com.example.thread", "com.example.reply"), space.collections)
  }

  @Test
  fun `space type definition without title parses`() {
    val document = parseDocument(
      """
      {
        "lexicon": 1,
        "id": "com.example.untitled",
        "defs": {
          "main": { "type": "space", "key": "tid", "collections": [] }
        }
      }
      """.trimIndent()
    )

    val space = assertIs<LexiconSpace>(document.defs["main"])
    assertNull(space.title)
    assertEquals(emptyList(), space.collections)
  }

  @Test
  fun `space type must be the main definition`() {
    assertFailsWith<IllegalArgumentException> {
      parseDocument(
        """
        {
          "lexicon": 1,
          "id": "com.example.forum",
          "defs": {
            "forum": { "type": "space", "key": "any", "collections": [] }
          }
        }
        """.trimIndent()
      )
    }
  }
}
