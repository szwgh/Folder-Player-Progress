package com.wing.folderplayer.data.prefs

import android.content.Context
import com.wing.folderplayer.ui.browser.SourceConfig
import com.wing.folderplayer.utils.LyricLine
import com.google.gson.Gson

data class CachedMetadata(
    val title: String = "",
    val artist: String = "",
    val folderName: String = "",
    val audioInfo: String = "",
    val coverUri: String? = null,
    val lyrics: Array<LyricLine> = emptyArray()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as CachedMetadata
        if (title != other.title) return false
        if (!lyrics.contentEquals(other.lyrics)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + lyrics.contentHashCode()
        return result
    }
}

class PlaybackPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("playback_prefs", Context.MODE_PRIVATE)
    private val fileProgressPrefs = context.getSharedPreferences("file_progress_prefs", Context.MODE_PRIVATE)
    private val folderProgressPrefs = context.getSharedPreferences("folder_progress_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    private fun normalizeMediaKey(mediaKey: String): String {
        return if (mediaKey.startsWith("file://")) {
            android.net.Uri.decode(mediaKey.removePrefix("file://"))
        } else {
            mediaKey
        }
    }

    private fun normalizeFolderKey(folderPath: String): String {
        return normalizeMediaKey(folderPath).trimEnd('/')
    }

    fun saveFolderLastMedia(folderPath: String?, mediaId: String?) {
        if (folderPath.isNullOrBlank() || mediaId.isNullOrBlank()) return
        folderProgressPrefs.edit()
            .putString(normalizeFolderKey(folderPath), normalizeMediaKey(mediaId))
            .apply()
    }

    fun getFolderLastMedia(folderPath: String?): String? {
        if (folderPath.isNullOrBlank()) return null
        return folderProgressPrefs.getString(normalizeFolderKey(folderPath), null)
    }

    fun saveFilePosition(mediaKey: String?, position: Long) {
        if (mediaKey.isNullOrBlank()) return
        val key = normalizeMediaKey(mediaKey)
        if (position <= 0L) {
            fileProgressPrefs.edit().remove(key).apply()
        } else {
            fileProgressPrefs.edit().putLong(key, position).apply()
        }
    }

    fun getFilePosition(mediaKey: String?): Long {
        if (mediaKey.isNullOrBlank()) return 0L
        return fileProgressPrefs.getLong(normalizeMediaKey(mediaKey), 0L)
    }

    fun clearFilePosition(mediaKey: String?) {
        if (mediaKey.isNullOrBlank()) return
        fileProgressPrefs.edit().remove(normalizeMediaKey(mediaKey)).apply()
    }

    fun savePlaybackState(source: SourceConfig?, folderPath: String?, mediaId: String?, position: Long) {
        prefs.edit().apply {
            putString("source_config", gson.toJson(source))
            putString("folder_path", folderPath)
            putString("last_media_id", mediaId)
            putLong("last_position", position)
            apply()
        }
    }

    fun getLastSourceConfig(): SourceConfig? {
        val json = prefs.getString("source_config", null) ?: return null
        return try { gson.fromJson(json, SourceConfig::class.java) } catch (e: Exception) { null }
    }

    fun getLastFolderPath(): String? = prefs.getString("folder_path", null)
    fun getLastMediaId(): String? = prefs.getString("last_media_id", null)
    fun getLastPosition(): Long = prefs.getLong("last_position", 0L)

    fun saveCachedMetadata(metadata: CachedMetadata) {
        prefs.edit().putString("cached_metadata", gson.toJson(metadata)).apply()
    }

    fun getCachedMetadata(): CachedMetadata? {
        val json = prefs.getString("cached_metadata", null) ?: return null
        return try { gson.fromJson(json, CachedMetadata::class.java) } catch (e: Exception) { null }
    }

    fun getCoverDisplaySize(): String = prefs.getString("cover_display_size", "STANDARD") ?: "STANDARD"
    fun saveCoverDisplaySize(size: String) {
        prefs.edit().putString("cover_display_size", size).apply()
    }

    fun getAutoNextFolder(): Boolean = prefs.getBoolean("auto_next_folder", false)
    fun saveAutoNextFolder(enabled: Boolean) {
        prefs.edit().putBoolean("auto_next_folder", enabled).apply()
    }

    fun savePosition(position: Long) {
        prefs.edit().putLong("last_position", position).apply()
    }

    fun getActivePlaylistId(): String = prefs.getString("active_playlist_id", "default") ?: "default"
    fun saveActivePlaylistId(id: String) {
        prefs.edit().putString("active_playlist_id", id).apply()
    }

    fun hasSeenSwipeGuide(): Boolean = prefs.getBoolean("has_seen_swipe_guide", false)
    fun setSwipeGuideSeen() {
        prefs.edit().putBoolean("has_seen_swipe_guide", true).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        fileProgressPrefs.edit().clear().apply()
        folderProgressPrefs.edit().clear().apply()
    }
}
