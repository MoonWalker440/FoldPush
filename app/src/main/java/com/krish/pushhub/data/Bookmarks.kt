package com.krish.pushhub.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A saved file: repo + branch + path. */
data class Bookmark(val repo: String, val branch: String, val path: String)

class BookmarkStore(context: Context) {
    private val prefs = context.getSharedPreferences("foldpush_bookmarks", Context.MODE_PRIVATE)

    fun load(): List<Bookmark> = try {
        val arr = JSONArray(prefs.getString("list", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Bookmark(o.getString("repo"), o.optString("branch"), o.getString("path"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<Bookmark>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("repo", it.repo).put("branch", it.branch).put("path", it.path))
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }
}
