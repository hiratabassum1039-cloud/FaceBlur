package com.example.faceblur.core

import android.content.Context
import android.content.SharedPreferences
import com.example.faceblur.model.MediaType
import com.example.faceblur.model.RecentEditItem
import org.json.JSONArray

/**
 * SharedPreferences JSON storage for recent edits with add, list, search, filter, and delete operations.
 */
class RecentEditsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun addRecentEdit(item: RecentEditItem) {
        val currentList = getRecentEdits().toMutableList()
        currentList.removeAll { it.id == item.id || (it.filePath.isNotEmpty() && it.filePath == item.filePath) }
        currentList.add(0, item)
        saveItems(currentList)
    }

    @Synchronized
    fun getRecentEdits(): List<RecentEditItem> {
        val jsonString = prefs.getString(KEY_RECENT_EDITS_JSON, null) ?: return emptyList()
        return try {
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<RecentEditItem>()
            for (i in 0 until jsonArray.length()) {
                val jsonObject = jsonArray.getJSONObject(i)
                list.add(RecentEditItem.fromJsonObject(jsonObject))
            }
            list.sortedByDescending { it.timestamp }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    @Synchronized
    fun searchRecentEdits(query: String): List<RecentEditItem> {
        if (query.isBlank()) return getRecentEdits()
        val lowerQuery = query.trim().lowercase()
        return getRecentEdits().filter {
            it.title.lowercase().contains(lowerQuery) ||
                    it.filePath.lowercase().contains(lowerQuery)
        }
    }

    @Synchronized
    fun filterByMediaType(mediaType: MediaType): List<RecentEditItem> {
        return getRecentEdits().filter { it.mediaType == mediaType }
    }

    @Synchronized
    fun filterByMediaType(mediaTypeString: String): List<RecentEditItem> {
        val type = try {
            MediaType.valueOf(mediaTypeString.uppercase())
        } catch (_: Exception) {
            null
        }
        return if (type != null) {
            filterByMediaType(type)
        } else {
            getRecentEdits()
        }
    }

    @Synchronized
    fun searchAndFilter(query: String?, mediaType: MediaType?): List<RecentEditItem> {
        var result = getRecentEdits()
        if (mediaType != null) {
            result = result.filter { it.mediaType == mediaType }
        }
        if (!query.isNullOrBlank()) {
            val lowerQuery = query.trim().lowercase()
            result = result.filter {
                it.title.lowercase().contains(lowerQuery) ||
                        it.filePath.lowercase().contains(lowerQuery)
            }
        }
        return result
    }

    @Synchronized
    fun deleteRecentEdit(id: String): Boolean {
        val currentList = getRecentEdits().toMutableList()
        val removed = currentList.removeAll { it.id == id }
        if (removed) {
            saveItems(currentList)
        }
        return removed
    }

    @Synchronized
    fun clearAll() {
        prefs.edit().remove(KEY_RECENT_EDITS_JSON).apply()
    }

    private fun saveItems(items: List<RecentEditItem>) {
        val jsonArray = JSONArray()
        items.forEach { item ->
            jsonArray.put(item.toJsonObject())
        }
        prefs.edit().putString(KEY_RECENT_EDITS_JSON, jsonArray.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "faceblur_recent_edits_prefs"
        private const val KEY_RECENT_EDITS_JSON = "recent_edits_json"
    }
}
