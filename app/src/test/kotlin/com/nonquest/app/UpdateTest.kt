package com.nonquest.app

import com.nonquest.app.update.ApkUpdatePolicy
import com.nonquest.app.update.UpdateIdentity
import com.nonquest.app.update.highlights
import com.nonquest.app.update.isGithubHost
import com.nonquest.app.update.isNewerVersion
import com.nonquest.app.update.newestRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URL

class UpdateTest {
    private val installed = UpdateIdentity("com.nonquest.app", 10, setOf("a", "b"))
    private val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    private fun copy(expected: Long, declared: Long = -1, digest: String? = null) =
        ApkUpdatePolicy.copyApk("abc".byteInputStream(), ByteArrayOutputStream(), expected, declared, digest) {}

    @Test
    fun comparesVersions() {
        listOf("v0.2.0" to "0.1.0", "0.1.10" to "0.1.9", "1.0.0" to "1.0.0-beta", "v1.0-beta.10" to "1.0-beta.2").forEach { (next, now) ->
            assertTrue(isNewerVersion(next, now))
            assertFalse(isNewerVersion(now, next))
        }
        assertFalse(isNewerVersion("v0.1.0", "0.1.0"))
        assertFalse(isNewerVersion("1.0.0+29", "1.0.0"))
    }

    @Test
    fun picksTheNewestReleaseWithOneApk() {
        fun release(tag: String, draft: Boolean, vararg files: String) =
            """{"tag_name":"$tag","name":null,"body":null,"draft":$draft,"assets":[${files.joinToString { """{"id":1,"name":"$it","size":3,"digest":null}""" }}]}"""
        val body = listOf(
            release("v0.0.9", false, "a.apk"), release("v0.0.10", false, "notes.txt", "a.APK"), release("v0.3", true, "a.apk"),
            release("v0.4", false), release("v0.5", false, "a.apk", "b.apk")
        ).joinToString(",", "[", "]")
        assertEquals("v0.0.10", newestRelease(body)?.tag)
        assertNull(newestRelease("[]"))
    }

    @Test
    fun readsNotesWithoutMarks() {
        val notes = newestRelease("""[{"tag_name":"v1","body":"## New\n\n- **Faster** list\n* `Claim` works","assets":[{"id":1,"name":"a.apk","size":3}]}]""")
        assertEquals(listOf("Faster list", "Claim works"), notes?.highlights())
    }

    @Test
    fun acceptsOnlyANewerFileWithTheSameSigners() {
        val next = installed.copy(version = 11)
        ApkUpdatePolicy.requireMatchingUpdate(installed, next)
        listOf(next.copy(packageName = "other"), installed, next.copy(signers = emptySet()), next.copy(signers = setOf("a"))).forEach {
            assertThrows(IllegalArgumentException::class.java) { ApkUpdatePolicy.requireMatchingUpdate(installed, it) }
        }
    }

    @Test
    fun checksSizeAndChecksum() {
        assertEquals(sha, copy(3, 3, ApkUpdatePolicy.shaFromMetadata("sha256:$sha")))
        assertThrows(IllegalArgumentException::class.java) { copy(3, 4) }
        assertThrows(IllegalStateException::class.java) { copy(4) }
        assertThrows(IllegalStateException::class.java) { copy(2) }
        assertThrows(IllegalArgumentException::class.java) { copy(3, digest = "f".repeat(64)) }
        assertThrows(IllegalArgumentException::class.java) { ApkUpdatePolicy.shaFromMetadata("sha256:bad") }
    }

    @Test
    fun followsRedirectsOnlyInsideGithub() {
        assertTrue(isGithubHost(URL("https://release-assets.githubusercontent.com/x")))
        listOf("http://github.com/x", "https://github.com.evil.test/x", "https://evilgithubusercontent.com/x", "https://a@github.com/x", "https://github.com:8443/x").forEach {
            assertFalse(isGithubHost(URL(it)))
        }
    }
}
