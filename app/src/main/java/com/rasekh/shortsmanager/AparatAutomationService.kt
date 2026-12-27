package com.rasekh.shortsmanager

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * Initial UI automation scaffold for Aparat 7.3.1.
 * It uses visible Persian labels instead of fixed screen coordinates.
 * Gallery thumbnail selection is intentionally conservative: if a unique target cannot
 * be identified, the service stops rather than publishing the wrong clip.
 */
class AparatAutomationService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastActionAt = 0L
    private var startedForId: String? = null
    private var attempts = 0

    override fun onServiceConnected() { super.onServiceConnected() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val id = QueueStore.pending(this) ?: return
        val item = QueueStore.all(this).firstOrNull { it.id == id } ?: return
        if (item.status != "در حال آماده‌سازی انتشار") return
        if (startedForId != id) { startedForId = id; attempts = 0 }
        if (System.currentTimeMillis() - lastActionAt < 900) return
        val root = rootInActiveWindow ?: return
        val appText = collectText(root).joinToString(" | ")
        if (appText.contains("پروفایل") || appText.contains("حساب کاربری")) {
            clickText(root, listOf("پروفایل", "حساب کاربری"))
        } else if (appText.contains("بارگذاری ویدیو") || appText.contains("بارگذاری ویدئو")) {
            clickText(root, listOf("بارگذاری ویدیو", "بارگذاری ویدئو"))
        } else if (appText.contains("ویدیو کوتاه") || appText.contains("ویدئوی کوتاه")) {
            clickText(root, listOf("ویدیو کوتاه", "ویدئوی کوتاه"))
        } else if (appText.contains("انتخاب از گالری")) {
            clickText(root, listOf("انتخاب از گالری"))
        } else if (appText.contains("انتخاب ویدیو از گالری") || appText.contains("انتخاب ویدئو از گالری") || appText.contains("ویدیوهای اخیر")) {
            val fileName = displayName(item.uri)
            val match = fileName?.let { root.findAccessibilityNodeInfosByText(it).firstOrNull() }
            val target = match?.let { if (it.isClickable) it else it.parent }
            if (target != null && target.isEnabled) target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else if (attempts++ > 20) fail(id, "نام فایل در گالری برای انتخاب مطمئن قابل شناسایی نبود؛ برای جلوگیری از انتشار ویدئوی اشتباه متوقف شد.")
        } else if (appText.contains("افزودن جزئیات")) {
            // The selected item may be confirmed by the gallery picker; continue only when the details screen appears.
            clickText(root, listOf("افزودن جزئیات"))
        } else if (appText.contains("امکان نظردهی") && appText.contains("انتشار ویدیو")) {
            val edit = findEditable(root)
            if (edit != null && edit.text.isNullOrEmpty()) {
                val caption = item.caption
                val args = android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, caption) }
                edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
            handler.postDelayed({ rootInActiveWindow?.let { clickText(it, listOf("انتشار ویدیو", "انتشار ویدئو")) } }, 700)
        } else if (appText.contains("آپلود شد") || appText.contains("بارگذاری شد")) {
            QueueStore.update(this, id, "منتشر شد")
            QueueStore.setPending(this, null)
            Notify.info(this, "انتشار موفق", "ویدئو با موفقیت بارگذاری شد.")
            ScheduleWorker.scheduleNext(this)
        } else if (attempts++ > 35) {
            fail(id, "صفحه آپارات شناسایی نشد. انتشار خودکار متوقف شد تا ویدئوی اشتباه منتشر نشود.")
        }
        lastActionAt = System.currentTimeMillis()
    }

    private fun displayName(uriString: String): String? {
        return try {
            contentResolver.query(android.net.Uri.parse(uriString), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) { null }
    }
    private fun collectText(n: AccessibilityNodeInfo): List<String> {
        val out = mutableListOf<String>(); n.text?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
        n.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
        for (i in 0 until n.childCount) n.getChild(i)?.let { out += collectText(it) }
        return out
    }
    private fun clickText(root: AccessibilityNodeInfo, labels: List<String>): Boolean {
        for (label in labels) {
            val nodes = root.findAccessibilityNodeInfosByText(label)
            for (found in nodes) {
                var node: AccessibilityNodeInfo? = found
                var depth = 0
                while (node != null && depth < 5) {
                    if (node.isClickable && node.isEnabled) { node.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true }
                    node = node.parent; depth++
                }
            }
        }
        return false
    }
    private fun findEditable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isEditable) return n
        for (i in 0 until n.childCount) findEditable(n.getChild(i) ?: continue)?.let { return it }
        return null
    }
    private fun fail(id: String, message: String) {
        QueueStore.update(this, id, "نیازمند بررسی")
        Notify.info(this, "انتشار خودکار متوقف شد", message)
        startedForId = null
    }
    override fun onInterrupt() {}
}
