package com.krish.pushhub.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A saved set of upload options, such as "TeleArchive.zip to the repo root on main". */
data class UploadPreset(
    val name: String,
    val branch: String,
    val targetDir: String,
    val extractZips: Boolean,
    val keepRoot: Boolean,
    val message: String,
    val newBranch: String = "",
    val openPr: Boolean = false,
    val compressImages: Boolean = false,
)

class PresetStore(context: Context) {
    private val prefs = context.getSharedPreferences("foldpush_presets", Context.MODE_PRIVATE)

    fun load(): List<UploadPreset> = try {
        val arr = JSONArray(prefs.getString("list", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            UploadPreset(
                o.getString("name"), o.optString("branch"), o.optString("targetDir"),
                o.optBoolean("extract"), o.optBoolean("keepRoot", true), o.optString("message"),
                o.optString("newBranch"), o.optBoolean("openPr"), o.optBoolean("compress"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<UploadPreset>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("name", it.name).put("branch", it.branch).put("targetDir", it.targetDir)
                    .put("extract", it.extractZips).put("keepRoot", it.keepRoot).put("message", it.message)
                    .put("newBranch", it.newBranch).put("openPr", it.openPr).put("compress", it.compressImages)
            )
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }
}
