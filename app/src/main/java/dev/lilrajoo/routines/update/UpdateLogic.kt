package dev.lilrajoo.routines.update

import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val RELEASES_LATEST_URL = "https://api.github.com/repos/lilrajoo/routines/releases/latest"

@Serializable
data class ReleaseAsset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long = 0,
)

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    val assets: List<ReleaseAsset> = emptyList(),
)

/** What the UI and the daily worker need to know about the latest release that has an APK. */
@Serializable
data class UpdateInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String,
    val apkSize: Long,
)

private val json = Json { ignoreUnknownKeys = true }

private val APK_NAME = Regex("^routines-v.+\\.apk$")

private val ALLOWED_HOSTS = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

/**
 * The release page with that version's changelog: the release's own GitHub link when it is a plain https
 * github.com page of this repo, otherwise the page built from the tag.
 */
fun changelogUrl(info: UpdateInfo): String {
    val fallback = "https://github.com/lilrajoo/routines/releases/tag/${info.tag}"
    val uri = try { URI(info.htmlUrl) } catch (e: Exception) { return fallback }
    val ok = uri.scheme == "https" && uri.host == "github.com" && (uri.path ?: "").startsWith("/lilrajoo/routines/releases/")
    return if (ok) info.htmlUrl else fallback
}

private fun parseVersion(raw: String): List<Int>? {
    val parts = raw.trim().removePrefix("v").split(".")
    if (parts.size != 3) return null
    val numbers = parts.map { part ->
        if (part.isEmpty() || !part.all { it in '0'..'9' }) return null
        part.toIntOrNull() ?: return null
    }
    return numbers
}

/** True when [remoteTag] (e.g. "v0.10.0") is a higher major.minor.patch than [installed]; false on any parse failure. */
fun isNewer(remoteTag: String, installed: String): Boolean {
    val remote = parseVersion(remoteTag) ?: return false
    val local = parseVersion(installed) ?: return false
    for (i in 0 until 3) {
        if (remote[i] != local[i]) return remote[i] > local[i]
    }
    return false
}

fun parseRelease(text: String): GithubRelease? =
    try {
        json.decodeFromString(GithubRelease.serializer(), text)
    } catch (e: Exception) {
        null
    }

/** The release asset named routines-v*.apk, or null. */
fun selectApk(assets: List<ReleaseAsset>): ReleaseAsset? = assets.firstOrNull { APK_NAME.matches(it.name) }

sealed interface CheckResult {
    data class Available(val info: UpdateInfo) : CheckResult
    data object UpToDate : CheckResult

    /** A newer release exists but has no routines-v*.apk asset. */
    data object NoApk : CheckResult
    data object Failed : CheckResult
}

/** Classifies the releases/latest response against the installed version. */
fun evaluateRelease(text: String, installed: String): CheckResult {
    val release = parseRelease(text) ?: return CheckResult.Failed
    if (!isNewer(release.tagName, installed)) return CheckResult.UpToDate
    val info = parseUpdateInfo(text) ?: return CheckResult.NoApk
    return CheckResult.Available(info)
}

/** Null when the JSON is invalid or the release has no routines-v*.apk asset. */
fun parseUpdateInfo(text: String): UpdateInfo? {
    val release = parseRelease(text) ?: return null
    val apk = selectApk(release.assets) ?: return null
    return UpdateInfo(
        tag = release.tagName,
        version = release.tagName.trim().removePrefix("v"),
        notes = release.body.orEmpty(),
        htmlUrl = release.htmlUrl.orEmpty(),
        apkUrl = apk.url,
        apkSize = apk.size,
    )
}

/** Only https URLs on github.com or objects.githubusercontent.com may be downloaded from. */
fun isAllowedDownloadUrl(url: String): Boolean {
    val uri = try {
        URI(url)
    } catch (e: Exception) {
        return false
    }
    return uri.scheme == "https" && uri.userInfo == null && uri.host?.lowercase() in ALLOWED_HOSTS
}

/** Opening the app looks for an update at most once every [gapMillis], so switching apps doesn't spam GitHub. */
fun openCheckDue(lastMillis: Long, now: Long, gapMillis: Long = 10 * 60_000L): Boolean =
    lastMillis == 0L || now - lastMillis >= gapMillis || now < lastMillis

/** API URL of one release, by version without the "v". */
fun releaseByTagUrl(version: String): String =
    "https://api.github.com/repos/lilrajoo/routines/releases/tags/v$version"

/** Show "What's new" once after the app moves to a new version (fresh installs mark it seen during welcome). */
fun shouldShowWhatsNew(lastSeen: String?, current: String): Boolean = lastSeen != current

/** Release notes markdown as plain text for the sheet: no headings marks, bold or the compare link; bullets as •. */
fun plainNotes(markdown: String): String =
    markdown.replace("\r\n", "\n").lines()
        .filterNot { it.trim().startsWith("**Full Changelog**") }
        .map { line ->
            line.trimEnd()
                .replace(Regex("^#+\\s*"), "")
                .replace(Regex("^\\s*[-*]\\s+"), "• ")
                .replace("**", "")
        }
        .joinToString("\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
