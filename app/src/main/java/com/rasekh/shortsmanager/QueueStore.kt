package com.rasekh.shortsmanager

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class QueueVideo(
    val id: String,
    val uri: String,
    val caption: String,
    val status: String = "در صف",
    val scheduledAt: Long = 0L
)

object QueueStore {
    private const val PREF = "rasekh_queue"
    private const val KEY = "items"
    private const val INTERVAL = "interval_hours"
    private const val START_AT = "start_at"
    private const val PENDING = "pending_id"

    fun all(c: Context): MutableList<QueueVideo> {
        val raw = c.getSharedPreferences(PREF, 0).getString(KEY, "[]") ?: "[]"
        val a = JSONArray(raw)
        val out = mutableListOf<QueueVideo>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out += QueueVideo(
                o.optString("id"), o.optString("uri"), o.optString("caption"),
                o.optString("status", "در صف"), o.optLong("scheduledAt", 0L)
            )
        }
        return out
    }

    fun save(c: Context, items: List<QueueVideo>) {
        val a = JSONArray()
        items.forEach {
            a.put(JSONObject().put("id", it.id).put("uri", it.uri)
                .put("caption", it.caption).put("status", it.status)
                .put("scheduledAt", it.scheduledAt))
        }
        c.getSharedPreferences(PREF, 0).edit().putString(KEY, a.toString()).apply()
    }

    fun addMany(c: Context, uris: List<Uri>, captions: List<String>) {
        val x = all(c)
        uris.forEachIndexed { index, uri ->
            x += QueueVideo(UUID.randomUUID().toString(), uri.toString(),
                captions.getOrElse(index) { "" })
        }
        save(c, x)
    }

    fun add(c: Context, uri: Uri, caption: String) = addMany(c, listOf(uri), listOf(caption))
    fun update(c: Context, id: String, status: String) {
        save(c, all(c).map { if (it.id == id) it.copy(status = status) else it })
    }
    fun updateSchedule(c: Context, id: String, at: Long) {
        save(c, all(c).map { if (it.id == id) it.copy(scheduledAt = at) else it })
    }
    // Night pause: local device time, daily from 00:00 (inclusive) to 07:00 (exclusive).
    fun nextAllowedTime(timeMillis: Long): Long {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = timeMillis }
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        if (hour < 7) {
            cal.set(java.util.Calendar.HOUR_OF_DAY, 7)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    // Adds elapsed publishing time while excluding the nightly 00:00-07:00 pause.
    fun addActiveMillis(startMillis: Long, durationMillis: Long): Long {
        var cursor = nextAllowedTime(startMillis)
        var remaining = durationMillis.coerceAtLeast(0L)
        while (remaining > 0L) {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = cursor }
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            val midnight = cal.timeInMillis
            val availableToday = midnight + 24L * 3_600_000L - cursor
            if (remaining <= availableToday) {
                cursor += remaining
                remaining = 0L
            } else {
                remaining -= availableToday
                cursor = nextAllowedTime(midnight + 24L * 3_600_000L)
            }
        }
        return nextAllowedTime(cursor)
    }

    fun scheduleAll(c: Context, firstAt: Long, intervalHours: Long) {
        var next = nextAllowedTime(firstAt)
        val intervalMillis = intervalHours.coerceIn(1, 168) * 3_600_000L
        val updated = all(c).map { item ->
            if (item.status == "در صف" || item.status == "منتظر بازشدن گوشی") {
                item.copy(scheduledAt = next).also { next = addActiveMillis(next, intervalMillis) }
            } else item
        }
        save(c, updated)
    }
    fun remove(c: Context, id: String) { save(c, all(c).filterNot { it.id == id }) }
    fun interval(c: Context): Long = c.getSharedPreferences(PREF, 0).getLong(INTERVAL, 3L).coerceIn(1, 168)
    fun setInterval(c: Context, hours: Long) {
        c.getSharedPreferences(PREF, 0).edit().putLong(INTERVAL, hours.coerceIn(1, 168)).apply()
    }
    fun pending(c: Context): String? = c.getSharedPreferences(PREF, 0).getString(PENDING, null)
    fun setPending(c: Context, id: String?) {
        c.getSharedPreferences(PREF, 0).edit().putString(PENDING, id).apply()
    }
    fun next(c: Context): QueueVideo? = all(c)
        .filter { it.status == "در صف" || it.status == "منتظر بازشدن گوشی" }
        .minByOrNull { if (it.scheduledAt > 0) it.scheduledAt else Long.MAX_VALUE }
}
