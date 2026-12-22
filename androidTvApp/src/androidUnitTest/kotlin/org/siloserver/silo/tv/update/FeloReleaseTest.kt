package org.siloserver.silo.tv.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeloReleaseTest {
    private val installed = "1.2.0-beta.34-fel.1"
    private val next = "1.2.0-beta.34-fel.2"
    private val abis = listOf("arm64-v8a", "armeabi-v7a")
    private val hash = "a".repeat(64)

    private fun asset(version: String, abi: String) =
        """{"name":"Felo-v$version-$abi.apk","state":"uploaded","digest":"sha256:$hash","size":4096}"""

    private fun release(version: String, assets: String = asset(version, abis.last())) =
        """{"tag_name":"v$version","draft":false,"prerelease":true,"body":"Changes","assets":[$assets]}"""

    @Test
    fun ordersRevisionBetaAndStableNumerically() {
        val versions = listOf(
            "1.2.0-beta.9-fel.10", installed, next, "1.2.0-beta.34-fel.10",
            "1.2.0-beta.35-fel.1", "1.2.0-fel.1", "1.2.1-beta.1-fel.1",
        ).map { requireNotNull(FeloVersion.parse(it)) }
        versions.zipWithNext().forEach { (a, b) -> assertTrue(a < b) }
        assertNull(FeloVersion.parse("1.2.0-beta.9999999999999-fel.1"))
    }

    @Test
    fun selectsHighestCompatiblePrereleaseAndUsesForkUrl() {
        val latest = "1.2.0-beta.35-fel.1"
        val feed = listOf(
            release("1.3.0-fel.1").replace("false", "true"),
            release("1.2.1-fel.1", asset("1.2.1-fel.1", "x86")),
            release(latest), release(next), release(installed),
        ).joinToString()
        val update = requireNotNull(findUpdate("[$feed]", installed, abis))
        assertEquals(latest, update.name)
        assertEquals("Changes", update.notes)
        assertEquals("https://github.com/signde/silo-android/releases/download/v$latest/Felo-v$latest-armeabi-v7a.apk", update.url)
        assertEquals(hash, update.sha256)
    }

    @Test
    fun prefersFirstSupportedAbi() {
        val assets = abis.reversed().joinToString { asset(next, it) }
        assertTrue(findUpdate("[${release(next, assets)}]", installed, abis)!!.url.endsWith("-arm64-v8a.apk"))
    }

    @Test
    fun ignoresOldUnrelatedOrIncompleteReleases() {
        val feed = listOf(
            release(installed), release("1.2.0-beta.33-fel.5"), release("0.3.0"),
            release("1.3.0-beta.38"), release("2.0.0-fel.1", asset(next, abis.last())),
            release(next).replace(hash, "invalid"), release(next).replace("uploaded", "starter"),
            release(next).replace("4096", "0"), release(next).replace("4096", "300000000"),
            release(next).replace("Felo-", "Other-"),
        ).joinToString()
        assertNull(findUpdate("[$feed]", installed, abis))
    }
}
