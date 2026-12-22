package org.siloserver.silo.tv.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

private const val DOWNLOADS = "https://github.com/signde/silo-android/releases/download"
private val versionPattern = Regex("""(\d+)\.(\d+)\.(\d+)(?:-beta\.(\d+))?-fel\.([1-9]\d*)""")
private val digestPattern = Regex("sha256:[0-9a-f]{64}")

internal data class FeloVersion(
    val major: Int, val minor: Int, val patch: Int, val beta: Int?, val revision: Int,
) : Comparable<FeloVersion> {
    override fun compareTo(other: FeloVersion) = compareValuesBy(
        this, other, { it.major }, { it.minor }, { it.patch },
        { it.beta == null }, { it.beta }, { it.revision },
    )

    companion object {
        fun parse(name: String): FeloVersion? {
            val parts = versionPattern.matchEntire(name)?.groupValues ?: return null
            return FeloVersion(
                parts[1].toIntOrNull() ?: return null,
                parts[2].toIntOrNull() ?: return null,
                parts[3].toIntOrNull() ?: return null,
                if (parts[4].isEmpty()) null else parts[4].toIntOrNull() ?: return null,
                parts[5].toIntOrNull() ?: return null,
            )
        }
    }
}

internal data class FeloRelease(
    val name: String,
    val notes: String,
    val url: String,
    val size: Int,
    val sha256: String,
)

private fun JsonObject.field(key: String) = (get(key) as? JsonPrimitive)?.content

// GitHub's /latest endpoint omits prereleases. Match only this fork's TV APKs.
internal fun findUpdate(json: String, installed: String, abis: List<String>): FeloRelease? {
    val current = requireNotNull(FeloVersion.parse(installed))
    val releases = Json.parseToJsonElement(json) as JsonArray
    return releases.filterIsInstance<JsonObject>().mapNotNull { release ->
        if (release.field("draft") != "false") return@mapNotNull null
        val tag = release.field("tag_name")?.takeIf { it.startsWith("v") } ?: return@mapNotNull null
        val name = tag.drop(1)
        val version = FeloVersion.parse(name) ?: return@mapNotNull null
        if (version <= current) return@mapNotNull null
        val assets = release["assets"] as? JsonArray ?: return@mapNotNull null
        val apk = abis.firstNotNullOfOrNull { abi ->
            val file = "Felo-$tag-$abi.apk"
            assets.filterIsInstance<JsonObject>().firstOrNull {
                it.field("name") == file && it.field("state") == "uploaded"
            }
        } ?: return@mapNotNull null
        val digest = apk.field("digest")?.takeIf(digestPattern::matches) ?: return@mapNotNull null
        val size = (apk["size"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
        if (size !in 1..(256 * 1024 * 1024)) return@mapNotNull null
        val url = "$DOWNLOADS/$tag/${apk.field("name")}"
        version to FeloRelease(name, release.field("body").orEmpty(), url, size, digest.removePrefix("sha256:"))
    }.maxByOrNull { it.first }?.second
}
