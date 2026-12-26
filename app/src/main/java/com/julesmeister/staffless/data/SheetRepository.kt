package com.julesmeister.staffless.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Stores all sheets as one small JSON file. Writes are atomic (temp file + rename). */
class SheetRepository(private val file: File) {

    fun load(): List<Sheet> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                Sheet(o.getString("id"), o.getString("title"), o.getString("source"), o.optLong("updatedAt", 0L))
            }
        } catch (e: Exception) {
            // Never silently throw away a user's sheets: keep the unreadable file aside.
            file.renameTo(File(file.parentFile, file.name + ".corrupt"))
            emptyList()
        }
    }

    @Synchronized
    fun save(sheets: List<Sheet>) {
        val arr = JSONArray()
        sheets.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("source", it.source).put("updatedAt", it.updatedAt))
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}
