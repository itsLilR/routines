package dev.lilrajoo.routines.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Network and installer plumbing for the in-app updater; the decisions live in UpdateLogic.kt. */
object UpdateClient {
    private const val TAG = "UpdateClient"
    private const val USER_AGENT = "Routines-Android"
    private const val TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5
    private const val MAX_RESPONSE_BYTES = 1_000_000

    /** Looks up the latest release and classifies it against [installed] (see [evaluateRelease]); Failed on any network or parse error. */
    suspend fun check(installed: String): CheckResult =
        fetchJson(RELEASES_LATEST_URL)?.let { evaluateRelease(it, installed) } ?: CheckResult.Failed

    /** The release notes of [version] (e.g. "1.5.0"), or null when they can't be loaded. */
    suspend fun fetchNotes(version: String): String? =
        fetchJson(releaseByTagUrl(version))?.let { parseRelease(it)?.body }

    /** GET a GitHub API URL; null on any network error, a non-200 reply or an oversized body. */
    private suspend fun fetchJson(url: String): String? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", USER_AGENT)
                conn.connectTimeout = TIMEOUT_MS
                conn.readTimeout = TIMEOUT_MS
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                val bytes = conn.inputStream.use { it.readNBytes(MAX_RESPONSE_BYTES + 1) }
                if (bytes.size > MAX_RESPONSE_BYTES) return@withContext null
                String(bytes, Charsets.UTF_8)
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "GitHub request failed", e)
            null
        }
    }

    /** Downloads the APK into cacheDir/updates, reporting 0..1 progress; deletes it on a size mismatch. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, "routines-v${info.version}.apk")
            try {
                var url = info.apkUrl
                var conn: HttpURLConnection? = null
                var hops = 0
                while (true) {
                    if (!isAllowedDownloadUrl(url)) throw IOException("Download URL not allowed")
                    conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        setRequestProperty("User-Agent", USER_AGENT)
                        connectTimeout = TIMEOUT_MS
                        readTimeout = TIMEOUT_MS
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val next = conn.getHeaderField("Location")
                        conn.disconnect()
                        if (next == null || ++hops > MAX_REDIRECTS) throw IOException("Bad redirect")
                        url = URL(URL(url), next).toString()
                        continue
                    }
                    if (code != HttpURLConnection.HTTP_OK) {
                        conn.disconnect()
                        throw IOException("HTTP $code")
                    }
                    break
                }
                val total = if (info.apkSize > 0) info.apkSize else conn.contentLengthLong
                try {
                    conn.inputStream.use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                done += n
                                if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                if (info.apkSize <= 0 || target.length() != info.apkSize) throw IOException("Size mismatch")
                target
            } catch (e: Throwable) {
                target.delete()
                throw e
            }
        }

    /** Hands the APK to PackageInstaller; the result arrives at [InstallResultReceiver]. */
    suspend fun install(context: Context, apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("routines.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
                // Mutable: the system adds the status extras to this intent.
                val pending = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(pending.intentSender)
            }
        } catch (e: Throwable) {
            try {
                installer.abandonSession(sessionId)
            } catch (e2: Exception) {
                Log.w(TAG, "Abandoning the install session failed", e2)
            }
            throw e
        }
    }
}
