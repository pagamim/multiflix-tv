package com.application.multiflix.update

import com.application.multiflix.i18n.l
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.application.multiflix.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

@Serializable
internal data class ReleaseAsset(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L,
    val digest: String? = null
)

@Serializable
internal data class GitHubRelease(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<ReleaseAsset> = emptyList()
)

@Serializable
private data class LocalizedReleaseNotes(
    val pt: List<String> = emptyList(),
    val en: List<String> = emptyList()
)

/** New version found in the GitHub releases of the public repository. */
data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String?,
    val notes: List<ChangelogItem> = emptyList()
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val downloadedBytes: Long, val totalBytes: Long) : UpdateState
    data class NeedsPermission(val release: ReleaseInfo) : UpdateState
    data class Installing(val release: ReleaseInfo) : UpdateState
    data class Error(val message: String, val release: ReleaseInfo? = null) : UpdateState
}

private val releaseJson = Json { ignoreUnknownKeys = true; isLenient = true }
private const val fixedApkAssetName = "multiflix-tv.apk"
private const val devApkAssetName = "multiflix-dev.apk"

// Patterns used by the updater are built inside runCatching on every call (never in a
// top-level/class initializer): a bad pattern is a bug, but it must never crash the app
// or make the update check fail for clients in the field (fix channel).
private fun apkAssetRegex(): Regex = Regex("""multiflix-tv-(\d+)\.apk""")
private fun releaseTagRegex(): Regex = Regex("""^[vV](\d+)\.(\d+)\.(\d+)(?:[-+].*)?$""")
private fun devReleaseTagRegex(): Regex = Regex("""^dev-(\d+)$""")

private fun regexMatchWhole(pattern: (() -> Regex), text: String): MatchResult? =
    runCatching { pattern().matchEntire(text) }.getOrNull()

/** Version code of a release tag like v1.2.7 (same rule as the CI workflow). */
internal fun versionCodeFromTag(tag: String): Int? = runCatching {
    versionCodeFromTagUnsafe(tag)
}.getOrNull()

private fun versionCodeFromTagUnsafe(tag: String): Int? {
    val match = regexMatchWhole(::releaseTagRegex, tag.trim()) ?: return null
    val major = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
    val minor = match.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
    val patch = match.groupValues.getOrNull(3)?.toIntOrNull() ?: return null
    return major * 10_000 + minor * 100 + patch
}

/**
 * Reads the latest GitHub release. The permanent asset is named multiflix-tv.apk and takes
 * its version from the release tag; older assets named multiflix-tv-<versionCode>.apk are
 * still accepted. The sha256 digest of the asset is used when GitHub provides it.
 */
internal fun parseLatestRelease(raw: String): ReleaseInfo? = runCatching {
    parseLatestReleaseUnsafe(raw)
}.getOrNull()

private fun parseLatestReleaseUnsafe(raw: String): ReleaseInfo? {
    val release = runCatching { releaseJson.decodeFromString<GitHubRelease>(raw) }.getOrNull() ?: return null
    if (release.draft || release.prerelease) return null
    val tagCode = versionCodeFromTag(release.tag_name)
    val best = release.assets.mapNotNull { asset ->
        val code = when {
            asset.name == fixedApkAssetName -> tagCode
            else -> regexMatchWhole(::apkAssetRegex, asset.name)?.groupValues?.getOrNull(1)?.toIntOrNull()
        } ?: return@mapNotNull null
        code to asset
    }.maxByOrNull { it.first } ?: return null
    val (code, apk) = best
    if (!apk.browser_download_url.startsWith("https://", ignoreCase = true)) return null
    val sha = assetSha256(apk)
    val versionName = release.tag_name.trim().removePrefix("v").removePrefix("V")
        .ifBlank { release.name.trim() }
        .ifBlank { code.toString() }
    return ReleaseInfo(
        versionCode = code,
        versionName = versionName,
        apkUrl = apk.browser_download_url,
        apkSize = apk.size,
        sha256 = sha,
        notes = parseReleaseNotes(release.body)
    )
}

private fun assetSha256(asset: ReleaseAsset): String? = asset.digest
    ?.trim()
    ?.lowercase(Locale.ROOT)
    ?.takeIf { it.startsWith("sha256:") }
    ?.removePrefix("sha256:")
    ?.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }

/**
 * Reads the newest dev build from the prerelease channel. Dev builds are published as
 * prereleases tagged dev-<versionCode> with a fixed multiflix-dev.apk asset, so they never
 * replace the production release returned by releases/latest.
 */
internal fun parseLatestDevRelease(raw: String): ReleaseInfo? = runCatching {
    parseLatestDevReleaseUnsafe(raw)
}.getOrNull()

private fun parseLatestDevReleaseUnsafe(raw: String): ReleaseInfo? {
    val releases = runCatching { releaseJson.decodeFromString<List<GitHubRelease>>(raw) }.getOrNull()
        ?: return null
    return releases.mapNotNull { release ->
        if (release.draft || !release.prerelease) return@mapNotNull null
        val tag = release.tag_name.trim()
        val code = regexMatchWhole(::devReleaseTagRegex, tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: return@mapNotNull null
        if (code <= 0) return@mapNotNull null
        val apk = release.assets.firstOrNull { it.name == devApkAssetName }
            ?: return@mapNotNull null
        if (!apk.browser_download_url.startsWith("https://", ignoreCase = true)) {
            return@mapNotNull null
        }
        val versionName = release.name.trim()
            .removePrefix("MultiFlix Dev ")
            .trim()
            .ifBlank { tag.removePrefix("dev-") }
        ReleaseInfo(
            versionCode = code,
            versionName = versionName,
            apkUrl = apk.browser_download_url,
            apkSize = apk.size,
            sha256 = assetSha256(apk),
            notes = parseReleaseNotes(release.body)
        )
    }.maxByOrNull { it.versionCode }
}

private fun markdownLinkRegex(): Regex = Regex("""\[([^\]]+)]\(([^)]+)\)""")

private fun cleanReleaseLine(line: String): String = runCatching {
    line.replace(markdownLinkRegex(), "$1")
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .trim()
}.getOrElse { line.trim() }

/**
 * Where the hidden MF_NOTES_JSON block starts. The block itself is cut with plain string
 * operations (indexOf/lastIndexOf), not a regex: a pattern error must never break the
 * updater or the app (the update check is the only fix channel for clients in the field).
 */
internal const val LOCALIZED_NOTES_MARKER = "MF_NOTES_JSON"

/**
 * Turns the release body written by the GitHub workflow into short changelog bullets.
 * When the body carries the hidden MF_NOTES_JSON block, both languages are kept; otherwise
 * bullet lines and their continuation lines are joined; headings and the APK signature
 * footer are ignored. Plain single-line bodies are kept as one note.
 */
internal fun parseReleaseNotes(body: String): List<ChangelogItem> = runCatching {
    parseReleaseNotesUnsafe(body)
}.getOrElse { emptyList() }

/** Extracts the JSON text between the marker comment and its closing comment, or null. */
private fun localizedNotesJson(body: String): String? {
    val markerIndex = body.indexOf(LOCALIZED_NOTES_MARKER)
    if (markerIndex < 0) return null
    val commentStart = body.lastIndexOf("<!--", markerIndex)
    if (commentStart < 0) return null
    val commentEnd = body.indexOf("-->", markerIndex)
    if (commentEnd < 0) return null
    val contentStart = body.indexOf('{', markerIndex)
    if (contentStart < 0 || contentStart > commentEnd) return null
    val contentEnd = body.lastIndexOf('}', commentEnd)
    if (contentEnd <= contentStart) return null
    return body.substring(contentStart, contentEnd + 1)
}

private fun parseReleaseNotesUnsafe(body: String): List<ChangelogItem> {
    val localized = localizedNotesJson(body)?.let { raw ->
        runCatching { releaseJson.decodeFromString<LocalizedReleaseNotes>(raw) }.getOrNull()
    }
    if (localized != null) {
        val pt = localized.pt.map { cleanReleaseLine(it) }.filter { it.isNotBlank() }
        val en = localized.en.map { cleanReleaseLine(it) }.filter { it.isNotBlank() }
        val count = maxOf(pt.size, en.size)
        if (count > 0) {
            return (0 until count).map { index ->
                val p = pt.getOrNull(index) ?: en.getOrNull(index) ?: ""
                val e = en.getOrNull(index) ?: p
                ChangelogItem(p, e)
            }
        }
    }
    val visibleBody = runCatching { body.replace(Regex("""(?s)<!--.*?-->"""), "") }.getOrElse { body }
    val items = mutableListOf<String>()
    var current: StringBuilder? = null
    fun flush() {
        current?.let { builder ->
            val text = cleanReleaseLine(builder.toString())
            if (text.isNotEmpty()) items.add(text)
        }
        current = null
    }
    visibleBody.lines().forEach { raw ->
        val line = raw.trim()
        when {
            line.isEmpty() -> flush()
            line.startsWith("#") -> flush()
            line.startsWith("- ") || line.startsWith("* ") -> {
                flush()
                current = StringBuilder(line.drop(2).trim())
            }
            current != null -> current?.append(' ')?.append(line)
        }
    }
    flush()
    val notes = items.filterNot { it.startsWith("APK assinado", ignoreCase = true) }
    if (notes.isNotEmpty()) return notes.map { ChangelogItem(it, it) }
    val fallback = visibleBody.lines()
        .map { cleanReleaseLine(it) }
        .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("APK assinado", ignoreCase = true) && !it.startsWith("###") }
        .joinToString(" ")
        .trim()
    return if (fallback.isEmpty()) emptyList() else listOf(ChangelogItem(fallback, fallback))
}

internal fun defaultReleasesApiUrl(devBuild: Boolean): String =
    if (devBuild) AppUpdater.DEV_RELEASES_API_URL else AppUpdater.RELEASES_API_URL

/**
 * In-app update from the public GitHub releases page (pagamim/multiflix-tv). Production builds
 * check the latest release; dev builds check prereleases tagged dev-<versionCode> so the two
 * channels never mix. Downloads the signed APK, verifies its SHA-256 when present, and opens
 * the Android installer confirmation. Android never installs an update without the user's
 * confirmation.
 */
class AppUpdater(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val devBuild: Boolean = BuildConfig.DEV_BUILD,
    private val apiUrl: String = defaultReleasesApiUrl(devBuild)
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val updateDir: File
        get() = File(context.cacheDir, "updates").apply { mkdirs() }

    /** Checks the latest release in the background. Never throws. */
    fun checkForUpdate() {
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Available ||
            current is UpdateState.Downloading || current is UpdateState.NeedsPermission ||
            current is UpdateState.Installing
        ) return
        _state.value = UpdateState.Checking
        scope.launch {
            val result = runCatching { fetchLatestRelease() }
            _state.value = result.fold(
                onSuccess = { release ->
                    when {
                        release == null -> UpdateState.UpToDate
                        release.versionCode > currentVersionCode -> UpdateState.Available(release)
                        else -> UpdateState.UpToDate
                    }
                },
                onFailure = { error ->
                    Log.w(TAG, "update check failed", error)
                    UpdateState.Error(l("Não foi possível verificar atualizações: ${error.message ?: "erro de rede"}", "Could not check for updates: ${error.message ?: "network error"}"))
                }
            )
        }
    }

    private suspend fun fetchLatestRelease(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "multiflix-tv")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            // Any parsing/pattern error must not abort the update check: fall back to no release.
            runCatching {
                if (devBuild) parseLatestDevRelease(body) else parseLatestRelease(body)
            }.getOrNull()
        }
    }

    /**
     * Downloads and opens the Android installer. When the app has no permission to install
     * packages, opens the system permission screen for this app instead.
     */
    fun downloadAndInstall() {
        val current = _state.value
        val release = when (current) {
            is UpdateState.Available -> current.release
            is UpdateState.NeedsPermission -> current.release
            is UpdateState.Error -> current.release
            else -> null
        }
        if (release == null) {
            checkForUpdate()
            return
        }
        if (!canInstallPackages()) {
            _state.value = UpdateState.NeedsPermission(release)
            openInstallPermissionSettings()
            return
        }
        _state.value = UpdateState.Downloading(release, 0L, release.apkSize)
        scope.launch {
            try {
                val apk = downloadApk(release)
                installApk(release, apk)
            } catch (e: Exception) {
                Log.w(TAG, "update failed", e)
                _state.value = UpdateState.Error(
                    l("Falha na atualização: ${e.message ?: "erro desconhecido"}", "Update failed: ${e.message ?: "unknown error"}"),
                    release
                )
            }
        }
    }

    private suspend fun downloadApk(release: ReleaseInfo): File = withContext(Dispatchers.IO) {
        val target = File(updateDir, "multiflix-tv-${release.versionCode}.apk")
        val request = Request.Builder()
            .url(release.apkUrl)
            .header("User-Agent", "multiflix-tv")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("download HTTP ${response.code}")
            val body = response.body ?: error(l("resposta vazia", "empty response"))
            val total = body.contentLength().takeIf { it > 0 } ?: release.apkSize
            val tmp = File(updateDir, target.name + ".part")
            var downloaded = 0L
            body.byteStream().use { input ->
                FileOutputStream(tmp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        _state.value = UpdateState.Downloading(release, downloaded, total)
                    }
                    output.fd.sync()
                }
            }
            if (downloaded <= 0L) {
                tmp.delete()
                error(l("arquivo vazio", "empty file"))
            }
            if (release.sha256 != null) {
                val actual = sha256(tmp)
                if (!actual.equals(release.sha256, ignoreCase = true)) {
                    tmp.delete()
                    error(l("verificação SHA-256 falhou", "SHA-256 verification failed"))
                }
            } else {
                Log.w(TAG, "release has no sha256 digest; downloaded $downloaded bytes")
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                error(l("não foi possível salvar o APK", "could not save the APK"))
            }
            target
        }
    }

    private fun installApk(release: ReleaseInfo, apk: File) {
        val archivePackage = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.packageName
        if (archivePackage != context.packageName) {
            throw IllegalStateException(l("O APK não corresponde a esta aplicação.", "The APK does not match this app."))
        }
        _state.value = UpdateState.Installing(release)
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(apk.length())
        }
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            session.openWrite("multiflix-tv.apk", 0L, apk.length()).use { output ->
                FileInputStream(apk).use { input -> input.copyTo(output) }
                session.fsync(output)
            }
            val intent = Intent(context, UpdateInstallReceiver::class.java)
                .setAction(UpdateInstallReceiver.ACTION_INSTALL_STATUS)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags = flags or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getBroadcast(context, release.versionCode, intent, flags)
            session.commit(pending.intentSender)
        } catch (e: Exception) {
            runCatching { session.abandon() }
            runCatching { installer.abandonSession(sessionId) }
            throw e
        } finally {
            runCatching { session.close() }
        }
    }

    /** Called by [UpdateInstallReceiver] with the result of the PackageInstaller session. */
    fun onInstallResult(status: Int, message: String?) {
        val current = _state.value
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> _state.value = UpdateState.Idle
            PackageInstaller.STATUS_PENDING_USER_ACTION -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                _state.value = if (current is UpdateState.Installing) UpdateState.Available(current.release) else current
            else -> {
                val detail = message?.takeIf { it.isNotBlank() } ?: l("código $status", "code $status")
                val release = (current as? UpdateState.Installing)?.release ?: (current as? UpdateState.Error)?.release
                _state.value = UpdateState.Error(l("Instalação não concluída: $detail", "Installation not completed: $detail"), release)
            }
        }
    }

    private fun canInstallPackages(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            // Before Android 8 the "install unknown apps" permission does not exist per app.
            true
        }

    private fun openInstallPermissionSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure {
                _state.value = UpdateState.Error(
                    l("Não foi possível abrir a permissão de instalação.", "Could not open the install permission."),
                    (_state.value as? UpdateState.NeedsPermission)?.release
                )
            }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "AppUpdater"
        const val RELEASES_API_URL = "https://api.github.com/repos/pagamim/multiflix-tv/releases/latest"
        const val DEV_RELEASES_API_URL = "https://api.github.com/repos/pagamim/multiflix-tv/releases?per_page=100"
    }
}
