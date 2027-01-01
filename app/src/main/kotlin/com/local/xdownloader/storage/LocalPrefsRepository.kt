package com.local.xdownloader.storage

import android.content.Context
import android.content.SharedPreferences
import com.local.xdownloader.model.AppPreferences
import com.local.xdownloader.model.DownloadEngineMode
import com.local.xdownloader.model.DownloadHistoryItem
import com.local.xdownloader.model.QualityPreference
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores user settings and local download history exclusively in private app SharedPreferences.
 * Cloud backup and device transfer are disabled in AndroidManifest.xml and data_extraction_rules.xml.
 */
class LocalPrefsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPreferences(): AppPreferences {
        return AppPreferences(
            autoDownloadOnShare = prefs.getBoolean(KEY_AUTO_DOWNLOAD, false),
            qualityPreference = QualityPreference.fromKey(prefs.getString(KEY_QUALITY, null)),
            engineMode = DownloadEngineMode.fromKey(prefs.getString(KEY_ENGINE_MODE, null))
        )
    }

    fun setAutoDownloadOnShare(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD, enabled).apply()
    }

    fun setQualityPreference(pref: QualityPreference) {
        prefs.edit().putString(KEY_QUALITY, pref.key).apply()
    }

    fun setEngineMode(mode: DownloadEngineMode) {
        prefs.edit().putString(KEY_ENGINE_MODE, mode.key).apply()
    }

    fun loadHistory(): List<DownloadHistoryItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        DownloadHistoryItem(
                            id = obj.optString("id"),
                            tweetId = obj.optString("tweetId"),
                            authorHandle = obj.optString("authorHandle").takeIf { it.isNotBlank() },
                            title = obj.optString("title"),
                            qualityLabel = obj.optString("qualityLabel"),
                            fileSizeBytes = obj.optLong("fileSizeBytes"),
                            contentUri = obj.optString("contentUri"),
                            displayName = obj.optString("displayName"),
                            timestampMs = obj.optLong("timestampMs"),
                            engineUsed = obj.optString("engineUsed")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addHistoryItem(item: DownloadHistoryItem) {
        val current = loadHistory().toMutableList()
        current.add(0, item)
        val trimmed = current.take(MAX_HISTORY_ITEMS)
        saveHistory(trimmed)
    }

    fun removeHistoryItem(id: String) {
        val filtered = loadHistory().filterNot { it.id == id }
        saveHistory(filtered)
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun saveHistory(items: List<DownloadHistoryItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("tweetId", item.tweetId)
                    put("authorHandle", item.authorHandle ?: "")
                    put("title", item.title)
                    put("qualityLabel", item.qualityLabel)
                    put("fileSizeBytes", item.fileSizeBytes)
                    put("contentUri", item.contentUri)
                    put("displayName", item.displayName)
                    put("timestampMs", item.timestampMs)
                    put("engineUsed", item.engineUsed)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "xlocaldl_private_prefs"
        private const val KEY_AUTO_DOWNLOAD = "auto_download_on_share"
        private const val KEY_QUALITY = "quality_preference"
        private const val KEY_ENGINE_MODE = "engine_mode"
        private const val KEY_HISTORY = "download_history_json"
        private const val MAX_HISTORY_ITEMS = 100
    }
}
