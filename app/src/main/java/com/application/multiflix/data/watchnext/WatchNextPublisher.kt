package com.application.multiflix.data.watchnext

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.application.multiflix.MainActivity
import com.application.multiflix.R
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.RecentEntry
import com.application.multiflix.i18n.l
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Publishes the "Abertos recentemente" (recently opened) titles to the system TV provider:
 *
 * 1. Watch Next programs: the standard source of the system "Continue a ver" / "Watch next"
 *    row on Android TV. Google TV only shows Watch Next rows from integrations approved by
 *    Google, so on a stock Google TV home these rows may stay hidden.
 * 2. A preview channel named "MultiFlix" with one preview program per title: the same
 *    app-channel mechanism that other apps use to show their own row of tiles on Android TV
 *    and on Google TV builds whose launcher shows app channels.
 *
 * Only the public Android TV provider API is used. Every call is best effort and never
 * throws into the caller.
 */
class WatchNextPublisher(private val context: Context) {

    suspend fun syncRecent(entries: List<RecentEntry>) = withContext(Dispatchers.IO) {
        runCatching { syncWatchNext(entries) }.onFailure { error ->
            if (error is SecurityException) Log.w(TAG, "watch next not allowed: ${error.message}")
            else Log.w(TAG, "watch next sync failed", error)
        }
        runCatching { syncPreviewChannel(entries) }.onFailure { error ->
            if (error is SecurityException) Log.w(TAG, "preview channel not allowed: ${error.message}")
            else Log.w(TAG, "preview channel sync failed", error)
        }
    }

    private fun syncWatchNext(entries: List<RecentEntry>) {
        val resolver = context.contentResolver
        if (context.packageManager.resolveContentProvider(TvContractCompat.AUTHORITY, 0) == null) {
            Log.i(TAG, "watch next provider not available")
            return
        }
        val ownRows = try {
            queryOwnRows()
        } catch (e: SecurityException) {
            Log.w(TAG, "no access to own watch next rows: ${e.message}")
            null
        }
        val rowsById = ownRows?.toMutableMap() ?: mutableMapOf()
        val keep = mutableSetOf<String>()
        var inserted = 0
        var updated = 0
        var removed = 0
        entries.take(MAX_ENTRIES).forEach { entry ->
            val values = contentValues(entry) ?: return@forEach
            val key = entry.item.id
            keep += key
            try {
                val rowId = rowsById[key]
                if (rowId != null) {
                    val changed = resolver.update(TvContractCompat.buildWatchNextProgramUri(rowId), values, null, null)
                    if (changed > 0) {
                        updated += 1
                        return@forEach
                    }
                }
                val newUri = resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                val newId = newUri?.lastPathSegment?.toLongOrNull()
                if (newId != null) {
                    rowsById[key] = newId
                    inserted += 1
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "watch next write not allowed: ${e.message}")
            } catch (e: Exception) {
                Log.w(TAG, "watch next write failed id=$key", e)
            }
        }
        if (ownRows != null) {
            rowsById.forEach { (key, rowId) ->
                if (key.isNotEmpty() && key !in keep) {
                    runCatching {
                        resolver.delete(TvContractCompat.buildWatchNextProgramUri(rowId), null, null)
                        removed += 1
                    }
                }
            }
        }
        Log.i(TAG, "watch next sync entries=${entries.size} inserted=$inserted updated=$updated removed=$removed")
    }

    /** Publishes the recent titles as programs of the app's "MultiFlix" preview channel. */
    private fun syncPreviewChannel(entries: List<RecentEntry>) {
        val resolver = context.contentResolver
        if (context.packageManager.resolveContentProvider(TvContractCompat.AUTHORITY, 0) == null) return
        val helper = PreviewChannelHelper(context)
        val channelId = ensurePreviewChannel(helper)
        if (channelId <= 0L) {
            Log.w(TAG, "preview channel not created")
            return
        }
        val ownRows = try {
            queryOwnPreviewPrograms()
        } catch (e: SecurityException) {
            Log.w(TAG, "no access to own preview programs: ${e.message}")
            null
        }
        val rowsById = ownRows?.toMutableMap() ?: mutableMapOf()
        val keep = mutableSetOf<String>()
        var inserted = 0
        var updated = 0
        var removed = 0
        entries.take(MAX_ENTRIES).forEachIndexed { index, entry ->
            val values = previewProgramValues(entry, channelId, index) ?: return@forEachIndexed
            val key = entry.item.id
            keep += key
            try {
                val rowId = rowsById[key]
                if (rowId != null) {
                    val uri = ContentUris.withAppendedId(TvContractCompat.PreviewPrograms.CONTENT_URI, rowId)
                    val changed = resolver.update(uri, values, null, null)
                    if (changed > 0) {
                        updated += 1
                        return@forEachIndexed
                    }
                }
                val newUri = resolver.insert(TvContractCompat.PreviewPrograms.CONTENT_URI, values)
                val newId = newUri?.lastPathSegment?.toLongOrNull()
                if (newId != null) {
                    rowsById[key] = newId
                    inserted += 1
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "preview program write not allowed: ${e.message}")
            } catch (e: Exception) {
                Log.w(TAG, "preview program write failed id=$key", e)
            }
        }
        if (ownRows != null) {
            rowsById.forEach { (key, rowId) ->
                if (key.isNotEmpty() && key !in keep) {
                    runCatching {
                        val uri = ContentUris.withAppendedId(TvContractCompat.PreviewPrograms.CONTENT_URI, rowId)
                        resolver.delete(uri, null, null)
                        removed += 1
                    }
                }
            }
        }
        Log.i(TAG, "preview channel id=$channelId entries=${entries.size} inserted=$inserted updated=$updated removed=$removed")
    }

    /** Returns the id of the app's preview channel, creating it the first time. */
    private fun ensurePreviewChannel(helper: PreviewChannelHelper): Long {
        helper.getAllChannels()
            ?.firstOrNull { it.internalProviderId == CHANNEL_PROVIDER_ID }
            ?.let { return it.id }
        val appLinkIntent = context.packageManager.getLeanbackLaunchIntentForPackage(context.packageName)
            ?: context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN).setClass(context, MainActivity::class.java)
        val builder = PreviewChannel.Builder()
            .setDisplayName(CHANNEL_NAME)
            .setDescription(l("Abertos recentemente", "Recently opened"))
            .setInternalProviderId(CHANNEL_PROVIDER_ID)
            .setAppLinkIntent(appLinkIntent)
        runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.ic_brand) }
            .getOrNull()
            ?.let { logo -> runCatching { builder.setLogo(logo) } }
        return helper.publishChannel(builder.build())
    }

    private fun queryOwnPreviewPrograms(): Map<String, Long> {
        val projection = arrayOf(
            TvContractCompat.PreviewPrograms._ID,
            TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            TvContractCompat.PreviewPrograms.COLUMN_PACKAGE_NAME
        )
        val result = mutableMapOf<String, Long>()
        context.contentResolver.query(
            TvContractCompat.PreviewPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(TvContractCompat.PreviewPrograms._ID)
            val keyCol = cursor.getColumnIndexOrThrow(TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            val pkgCol = cursor.getColumnIndex(TvContractCompat.PreviewPrograms.COLUMN_PACKAGE_NAME)
            while (cursor.moveToNext()) {
                val pkg = if (pkgCol >= 0) cursor.getString(pkgCol) else null
                if (pkg != null && pkg != context.packageName) continue
                val key = cursor.getString(keyCol) ?: continue
                result[key] = cursor.getLong(idCol)
            }
        }
        return result
    }

    private fun previewProgramValues(entry: RecentEntry, channelId: Long, index: Int): ContentValues? {
        val item = entry.item
        if (item.id.isBlank() || item.title.isBlank()) return null
        val episode = entry.episode
        val season = entry.season
        val type = when {
            item.type == MediaType.SERIES && episode != null -> TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE
            item.type == MediaType.SERIES -> TvContractCompat.PreviewPrograms.TYPE_TV_SERIES
            else -> TvContractCompat.PreviewPrograms.TYPE_MOVIE
        }
        val builder = PreviewProgram.Builder()
            .setChannelId(channelId)
            .setType(type)
            .setTitle(item.title.take(120))
            .setDescription(description(entry))
            .setInternalProviderId(item.id)
            .setIntentUri(watchNextIntent(item))
            .setStartTimeUtcMillis(entry.lastOpenedAt.coerceAtLeast(1L))
            .setWeight((MAX_ENTRIES - index).coerceAtLeast(1))
        if (item.type == MediaType.SERIES) {
            runCatching { builder.setSeriesId(item.id) }
            if (season != null) runCatching { builder.setSeasonNumber(season) }
            if (episode != null) runCatching { builder.setEpisodeNumber(episode) }
        }
        item.posterUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }?.let { url ->
            runCatching {
                builder.setPosterArtUri(Uri.parse(url))
                builder.setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
            }
        }
        val thumbnail = item.backdropUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: item.posterUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        thumbnail?.let { url ->
            runCatching {
                builder.setThumbnailUri(Uri.parse(url))
                builder.setThumbnailAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9)
            }
        }
        item.durationMinutes?.takeIf { it > 0 }?.let { minutes ->
            runCatching { builder.setDurationMillis(minutes * 60_000) }
        }
        return runCatching { builder.build().toContentValues() }.getOrNull()
    }

    private fun queryOwnRows(): Map<String, Long> {
        val projection = arrayOf(
            TvContractCompat.WatchNextPrograms._ID,
            TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            TvContractCompat.WatchNextPrograms.COLUMN_PACKAGE_NAME
        )
        val result = mutableMapOf<String, Long>()
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(TvContractCompat.WatchNextPrograms._ID)
            val keyCol = cursor.getColumnIndexOrThrow(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            val pkgCol = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_PACKAGE_NAME)
            while (cursor.moveToNext()) {
                val pkg = if (pkgCol >= 0) cursor.getString(pkgCol) else null
                if (pkg != null && pkg != context.packageName) continue
                val key = cursor.getString(keyCol) ?: continue
                result[key] = cursor.getLong(idCol)
            }
        }
        return result
    }

    private fun contentValues(entry: RecentEntry): ContentValues? {
        val item = entry.item
        if (item.id.isBlank() || item.title.isBlank()) return null
        val episode = entry.episode
        val season = entry.season
        val type = when {
            item.type == MediaType.SERIES && episode != null -> TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
            item.type == MediaType.SERIES -> TvContractCompat.WatchNextPrograms.TYPE_TV_SERIES
            else -> TvContractCompat.WatchNextPrograms.TYPE_MOVIE
        }
        val builder = WatchNextProgram.Builder()
            .setType(type)
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setTitle(item.title.take(120))
            .setDescription(description(entry))
            .setContentId(item.id)
            .setInternalProviderId(item.id)
            .setLastEngagementTimeUtcMillis(entry.lastOpenedAt.coerceAtLeast(1L))
            .setIntentUri(watchNextIntent(item))
        if (item.type == MediaType.SERIES) {
            runCatching { builder.setSeriesId(item.id) }
            if (season != null) runCatching { builder.setSeasonNumber(season) }
            if (episode != null) runCatching { builder.setEpisodeNumber(episode) }
        }
        item.posterUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }?.let { url ->
            runCatching {
                builder.setPosterArtUri(Uri.parse(url))
                builder.setPosterArtAspectRatio(TvContractCompat.WatchNextPrograms.ASPECT_RATIO_2_3)
            }
        }
        val thumbnail = item.backdropUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: item.posterUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        thumbnail?.let { url ->
            runCatching {
                builder.setThumbnailUri(Uri.parse(url))
                builder.setThumbnailAspectRatio(TvContractCompat.WatchNextPrograms.ASPECT_RATIO_16_9)
            }
        }
        item.durationMinutes?.takeIf { it > 0 }?.let { minutes ->
            runCatching { builder.setDurationMillis(minutes * 60_000) }
        }
        return builder.build().toContentValues()
    }

    private fun description(entry: RecentEntry): String {
        val item = entry.item
        val synopsis = item.synopsis?.trim().orEmpty()
        if (synopsis.isNotEmpty()) return synopsis.take(260)
        val season = entry.season
        val episode = entry.episode
        if (season != null && episode != null) return "T$season E$episode"
        return if (item.type == MediaType.SERIES) l("Série", "Series") else l("Filme", "Movie")
    }

    /** Explicit in-app intent; the launcher sends it back when the user selects the tile. */
    internal fun watchNextIntent(item: MediaItem): Uri {
        val intent = Intent(Intent.ACTION_VIEW)
            .setClass(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_WATCH_NEXT_ITEM_ID, item.id)
        return Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME))
    }

    companion object {
        private const val TAG = "MultiFlixWatchNext"
        private const val MAX_ENTRIES = 20
        private const val CHANNEL_PROVIDER_ID = "multiflix-recent"
        private const val CHANNEL_NAME = "MultiFlix"
    }
}
