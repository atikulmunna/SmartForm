package com.app.smartform.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {

    private val sha = "ab".repeat(32)

    private fun json(version: String = "2.1.0", file: String = "SmartForm-arm64-v8a.apk", sha256: String = sha, minSdk: Int = 26) = """
        {"version": "$version", "minSdk": $minSdk, "notes": ["First", "Second"], "files": {
          "arm64-v8a": {"name": "$file", "size": 48752981, "sha256": "$sha256"},
          "universal": {"name": "SmartForm-universal.apk", "size": 138201948, "sha256": "$sha"}},
         "added later": 1}"""

    private fun parse(json: String, vararg abis: String = arrayOf("arm64-v8a", "armeabi-v7a"), sdk: Int = 34) =
        Release.parse(json, abis.toList(), sdk)

    @Test
    fun release_isReadWithTheFileForThisPhone() {
        val release = parse(json())!!
        assertEquals("2.1.0", release.version)
        assertEquals(listOf("First", "Second"), release.notes)
        assertEquals("https://github.com/atikulmunna/SmartForm/releases/download/v2.1.0/SmartForm-arm64-v8a.apk", release.url)
        assertEquals(49, release.megabytes)
    }

    @Test
    fun otherProcessors_getTheUniversalFile() {
        assertEquals("SmartForm-universal.apk", parse(json(), "x86_64")!!.file)
    }

    @Test
    fun tooOldAndroid_isNotOffered() {
        assertNull(parse(json(minSdk = 30), sdk = 29))
        assertEquals("2.1.0", parse(json(minSdk = 30), sdk = 30)?.version)
    }

    @Test
    fun nonsense_isIgnored() {
        assertNull(parse("<html>Sign in to this Wi-Fi</html>"))
        assertNull(parse("{}"))
        assertNull(parse(json(version = "2.1/../../../someone/else")))
        assertNull(parse(json(file = "../../other.apk")))
        assertNull(parse(json(sha256 = "")))
    }

    @Test
    fun versionsAreComparedByNumber() {
        for ((newer, older) in listOf("2.10.0" to "2.9.9", "2.0.1" to "2.0.0", "3" to "2.9", "2.0.0" to "1.1.0")) {
            assertTrue("$newer > $older", Release.isNewer(newer, older))
            assertFalse("$older < $newer", Release.isNewer(older, newer))
        }
        for ((a, b) in listOf("2.0" to "2.0.0", "2.0.0-dev" to "2.0.0")) {
            assertFalse(Release.isNewer(a, b))
            assertFalse(Release.isNewer(b, a))
        }
    }
}
