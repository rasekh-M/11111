package com.rasekh.shortsmanager

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class QueueVideo(val id: String, val uri: String, val caption: String, val status: String = "در صف")

object QueueStore {
    private const val PREF = "rasekh_queue"
    private const val KEY = "items"
    private const val INTERVAL = "interval_hours"
    private const val PENDING = "pending_id"
    fun all(c: Context): MutableList<QueueVideo> {
        val raw = c.getSharedPreferences(PREF, 0).getString(KEY, "[]") ?: "[]"
        val a = JSONArray(raw); val out = mutableListOf<QueueVideo>()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); out += QueueVideo(o.optString("id"), o.optString("uri"), o.optString("caption"), o.optString("status", "در صف")) }
        return out
    }
    fun save(c: Context, items: List<QueueVideo>) {
        val a = JSONArray(); items.forEach { a.put(JSONObject().put("id", it.id).put("uri", it.uri).put("caption", it.caption).put("status", it.status)) }
        c.getSharedPreferences(PREF, 0).edit().putString(KEY, a.toString()).apply()
    }
    fun add(c: Context, uri: Uri, caption: String) { val x = all(c); x += QueueVideo(UUID.randomUUID().toString(), uri.toString(), caption); save(c, x) }
    fun update(c: Context, id: String, status: String) { save(c, all(c).map { if (it.id == id) it.copy(status = status) else it }) }
    fun remove(c: Context, id: String) { save(c, all(c).filterNot { it.id == id }) }
    fun interval(c: Context): Long = c.getSharedPreferences(PREF, 0).getLong(INTERVAL, 3L).coerceIn(1, 168)
    fun setInterval(c: Context, hours: Long) { c.getSharedPreferences(PREF, 0).edit().putLong(INTERVAL, hours.coerceIn(1, 168)).apply() }
    fun pending(c: Context): String? = c.getSharedPreferences(PREF, 0).getString(PENDING, null)
    fun setPending(c: Context, id: String?) { c.getSharedPreferences(PREF, 0).edit().putString(PENDING, id).apply() }
    fun next(c: Context): QueueVideo? = all(c).firstOrNull { it.status == "در صف" || it.status == "منتظر بازشدن گوشی" }
}
