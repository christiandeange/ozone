package sh.christian.ozone.api

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StringTypesTest {

  private val space = "at:space/did:plc:group/com.example.group2/default"
  private val spaceReference = "$space/did:plc:author/app.bsky.feed.post/abc"

  @Test
  fun publicUris() {
    for (value in listOf(
      "at://user.bsky.social",
      "at://did:web:localhost%3A8080",
      "at://did:plc:abc/app.bsky.feed.post",
      "at://user.bsky.social/com.example.post2/a_~.:-",
    )) {
      assertTrue(AtUri.Regex.matches(value), value)
      assertEquals(value, AtUri(value).atUri)
    }
  }

  @Test
  fun invalidPublicUris() {
    for (value in listOf(
      "AT://user.bsky.social",
      "at://",
      "at://localhost",
      "at://user.123",
      "at://did:PLC:abc",
      "at://did:plc:abc%",
      "at://user.bsky.social/",
      "at://user.bsky.social//app.bsky.feed.post",
      "at://user.bsky.social/app.bsky",
      "at://user.bsky.social/app.bsky.feed.post/abc/",
      "at://user.bsky.social/app.bsky.feed.post/abc/extra",
      "at://user.bsky.social/app.bsky.feed.post/abc?q=1",
    )) {
      assertFalse(AtUri.Regex.matches(value), value)
      assertFailsWith<IllegalArgumentException>(value) { AtUri(value) }
    }
  }

  @Test
  fun spaceReferencesAndRecords() {
    val ref = SpaceRef("$space#/members/0")
    assertEquals(Did("did:plc:group"), ref.spaceDid)
    assertEquals(Nsid("com.example.group2"), ref.spaceType)
    assertEquals(RKey("default"), ref.skey)
    assertEquals(space, SpaceRef(space).spaceRef)
    assertEquals(space, AtUri(space).atUri)
    assertEquals(spaceReference, AtUri(spaceReference).atUri)
    assertFailsWith<IllegalArgumentException> { SpaceRef(spaceReference) }
    assertFailsWith<IllegalArgumentException> { SpaceRef("at://user.bsky.social") }
  }

  @Test
  fun invalidSpaceUris() {
    for (value in listOf(
      "at:space/user.bsky.social/com.example.group/default",
      "at:space/did:plc:group/com.example/default",
      "at:space/did:plc:group/com.example.group",
      "$space/",
      "$space?query",
      "$space/user.bsky.social/app.bsky.feed.post/abc",
      "$space/did:plc:author",
      "$space/did:plc:author/app.bsky.feed.post",
      "$space/did:plc:author/short/abc",
      "$spaceReference/extra",
    )) {
      assertFailsWith<IllegalArgumentException>(value) { AtUri(value) }
      assertFailsWith<IllegalArgumentException>(value) { SpaceRef(value) }
    }
  }

  @Test
  fun recordKeyRulesApplyToEveryKey() {
    val maxKey = "k".repeat(512)
    assertEquals(maxKey, RKey(maxKey).rkey)
    assertEquals(RKey(maxKey), SpaceRef("at:space/did:plc:group/com.example.group/$maxKey").skey)
    for (key in listOf("", ".", "..", "%23", "a b", "é", maxKey + "k")) {
      val ref = "at:space/did:plc:group/com.example.group/$key"
      assertFailsWith<IllegalArgumentException>(key) { RKey(key) }
      assertFailsWith<IllegalArgumentException>(key) { AtUri("at://user.test/app.bsky.feed.post/$key#/field") }
      assertFailsWith<IllegalArgumentException>(key) { SpaceRef("$ref#/field") }
      assertFailsWith<IllegalArgumentException>(key) { AtUri("$ref/did:plc:author/app.bsky.feed.post/abc") }
      assertFailsWith<IllegalArgumentException>(key) { AtUri("$space/did:plc:author/app.bsky.feed.post/$key") }
    }
  }

  @Test
  fun identifierLimitsApplyToIndividualSegments() {
    val did = "did:plc:".padEnd(2048, 'a')
    val handle = ("a".repeat(63) + ".").repeat(3) + "b".repeat(61)
    val name = "c".repeat(63)
    val nsid = "$handle.$name"
    val longNsid = "${handle}b.$name"
    val uri = "at:space/$did/$nsid/key/$did/$nsid/key"
    assertFailsWith<IllegalArgumentException> { Did(did + "a") }
    assertFailsWith<IllegalArgumentException> { Handle(handle + "b") }
    assertFailsWith<IllegalArgumentException> { Nsid(longNsid) }
    assertFailsWith<IllegalArgumentException> { AtUri("at://${did}a") }
    assertFailsWith<IllegalArgumentException> { AtUri("at://${handle}b") }
    assertFailsWith<IllegalArgumentException> { SpaceRef("at:space/$did/$longNsid/key") }
  }

  @Test
  fun nsidNameAllowsDigitsAfterTheFirstLetter() {
    assertTrue(Nsid.Regex.matches("com.123.feed2"))
    assertEquals("post2V3", Nsid("com.example.post2V3").name)
    for (value in listOf("com.example.2post", "com.example.post-2", "com.example." + "a".repeat(64))) {
      assertFailsWith<IllegalArgumentException>(value) { Nsid(value) }
    }
  }

  @Test
  fun fragments() {
    for (base in listOf("at://user.test", space, spaceReference)) {
      for (fragment in listOf("#/", "#/a/b/", "#/[]:@!$&'()*+,;=~", "#/%F0%9F%98%80%23")) {
        assertEquals(base + fragment, AtUri(base + fragment).atUri)
      }
      for (fragment in listOf("#", "#text", "#/a#/b", "#/a?b", "#/é", "#/a b", "#/%")) {
        assertFailsWith<IllegalArgumentException>(fragment) { AtUri(base + fragment) }
      }
    }
  }

  @Test
  fun fragmentEscapesMustEncodeUtf8() {
    for (escaped in listOf("%00", "%c2%80", "%e0%A0%80", "%Ed%9f%bf", "%F0%90%80%80", "%F4%8F%BF%BF")) {
      val value = "$space#/$escaped"
      assertTrue(SpaceRef.Regex.matches(value), escaped)
      assertEquals(value, AtUri(value).atUri)
    }
    for (escaped in listOf("%zz", "%FF", "%C3", "%C0%80", "%E0%80%80", "%ED%A0%80", "%F0%80%80%80", "%F4%90%80%80")) {
      val value = "$space#/$escaped"
      assertFalse(SpaceRef.Regex.matches(value), escaped)
      assertFailsWith<IllegalArgumentException>(escaped) { AtUri(value) }
      assertFailsWith<IllegalArgumentException>(escaped) { SpaceRef(value) }
    }
  }

  @Test
  fun lengthIncludesFragment() {
    val value = "$space#/".padEnd(8192, 'a')
    assertEquals(value, AtUri(value).atUri)
    assertEquals(value, SpaceRef(value).spaceRef)
    assertFalse(SpaceRef.Regex.matches(value + "a"))
    assertFailsWith<IllegalArgumentException> { AtUri(value + "a") }
    assertFailsWith<IllegalArgumentException> { SpaceRef(value + "a") }

    val escaped = "$space#/" + "a%41".repeat(2000)
    assertEquals(escaped, AtUri(escaped).atUri)
  }

  @Test
  fun deserializationChecksUrisAndPreservesEncoding() {
    val value = "$spaceReference#/%2F"
    assertEquals(AtUri(value), Json.decodeFromString<AtUri>("\"$value\""))
    assertFailsWith<IllegalArgumentException> { Json.decodeFromString<AtUri>("\"$spaceReference/\"") }
  }
}
