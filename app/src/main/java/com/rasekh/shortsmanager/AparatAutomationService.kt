package com.rasekh.shortsmanager

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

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
    private var ocrInFlight = false
    private var lastOcrAt = 0L
    private lateinit var localOcr: OnDeviceOcr

    override fun onServiceConnected() {
        super.onServiceConnected()
        localOcr = OnDeviceOcr(this, java.util.concurrent.Executor { command -> handler.post(command) })
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val id = QueueStore.pending(this) ?: return
        val item = QueueStore.all(this).firstOrNull { it.id == id } ?: return
        if (item.status != "در حال آماده‌سازی انتشار") return
        if (startedForId != id) { startedForId = id; attempts = 0 }
        if (System.currentTimeMillis() - lastActionAt < 900) return
        val root = rootInActiveWindow ?: return
        val appText = collectText(root).joinToString(" | ")
        if (appText.contains("پروفایل") || appText.contains("حساب کاربری")) {
            clickSmart(root, listOf("پروفایل", "حساب کاربری"))
        } else if (appText.contains("بارگذاری ویدیو") || appText.contains("بارگذاری ویدئو")) {
            clickSmart(root, listOf("بارگذاری ویدیو", "بارگذاری ویدئو"))
        } else if (appText.contains("ویدیو کوتاه") || appText.contains("ویدئوی کوتاه")) {
            clickSmart(root, listOf("ویدیو کوتاه", "ویدئوی کوتاه"))
        } else if (appText.contains("انتخاب از گالری")) {
            clickSmart(root, listOf("انتخاب از گالری"))
        } else if (appText.contains("انتخاب ویدیو از گالری") || appText.contains("انتخاب ویدئو از گالری") || appText.contains("ویدیوهای اخیر")) {
            val fileName = displayName(item.uri)
            val match = fileName?.let { root.findAccessibilityNodeInfosByText(it).firstOrNull() }
            val target = match?.let { if (it.isClickable) it else it.parent }
            if (target != null && target.isEnabled) target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else if (attempts++ > 20) fail(id, "نام فایل در گالری برای انتخاب مطمئن قابل شناسایی نبود؛ برای جلوگیری از انتشار ویدئوی اشتباه متوقف شد.")
        } else if (appText.contains("افزودن جزئیات")) {
            // The selected item may be confirmed by the gallery picker; continue only when the details screen appears.
            clickSmart(root, listOf("افزودن جزئیات"))
        } else if (appText.contains("امکان نظردهی") && appText.contains("انتشار ویدیو")) {
            val edit = findEditable(root)
            if (edit != null && edit.text.isNullOrEmpty()) {
                val caption = item.caption
                val args = android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, caption) }
                edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
            handler.postDelayed({ rootInActiveWindow?.let { clickSmart(it, listOf("انتشار ویدیو", "انتشار ویدئو")) } }, 700)
        } else if (appText.contains("آپلود شد") || appText.contains("بارگذاری شد")) {
            QueueStore.update(this, id, "منتشر شد")
            QueueStore.setPending(this, null)
            Notify.info(this, "انتشار موفق", "ویدئو با موفقیت بارگذاری شد.")
            ScheduleWorker.scheduleNext(this)
        } else {
            // OCR fallback for controls whose text is drawn into the screen but not exposed
            // through Android's accessibility node tree. It only taps a unique exact label.
            clickSmart(root, listOf("بارگذاری ویدیو", "بارگذاری ویدئو", "افزودن جزئیات", "انتشار ویدیو", "انتشار ویدئو"))
            if (attempts++ > 35) {
                fail(id, "صفحه آپارات شناسایی نشد. انتشار خودکار متوقف شد تا ویدئوی اشتباه منتشر نشود.")
            }
        }
        lastActionAt = System.currentTimeMillis()
    }

    /** First use Android's accessibility tree; OCR is an on-device fallback for unlabeled controls. */
    private fun clickSmart(root: AccessibilityNodeInfo, labels: List<String>): Boolean {
        if (clickText(root, labels)) return true
        if (Build.VERSION.SDK_INT < 30 || !::localOcr.isInitialized || ocrInFlight ||
            System.currentTimeMillis() - lastOcrAt < 1800L) return false
        ocrInFlight = true
        lastOcrAt = System.currentTimeMillis()
        localOcr.readScreen({ hits ->
            ocrInFlight = false
            val normalizedLabels = labels.map { normalize(it) }
            val matches = hits.filter { hit ->
                val t = normalize(hit.text)
                normalizedLabels.any { wanted -> t.contains(wanted) || wanted.contains(t) && t.length >= 5 }
            }
            // Never tap if OCR found more than one plausible target.
            if (matches.size == 1) {
                val r = matches[0].bounds
                val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
                val gesture = android.accessibilityservice.GestureDescription.Builder()
                    .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 90))
                    .build()
                dispatchGesture(gesture, null, handler)
            }
        }, { ocrInFlight = false })
        return false
    }

    private fun normalize(value: String): String = value
        .replace("\u200c", "").replace(" ", "").replace("ي", "ی").replace("ك", "ک")
        .lowercase(java.util.Locale.ROOT)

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
