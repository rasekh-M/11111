package com.rasekh.shortsmanager

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.work.WorkManager

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var interval: EditText
    private var selectedUri: Uri? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notify.channel(this)
        if (Build.VERSION.SDK_INT >= 33) ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 22)
        buildUi()
    }
    private fun buildUi() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 24, 22, 20); setBackgroundColor(0xFF101116.toInt()) }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply { text = "RASEKH SHORTS"; textSize = 25f; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER; setPadding(0, 8, 0, 18) }
        body.addView(title)
        body.addView(text("مدیر صف و زمان‌بندی انتشار Shorts آپارات", 15, 0xFFBFC4D2.toInt()))
        val add = button("＋ افزودن ویدئو از گالری") { val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "video/*"; addCategory(Intent.CATEGORY_OPENABLE); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }; startActivityForResult(i, 10) }
        body.addView(add)
        body.addView(text("فاصله بین انتشارها (ساعت)", 14, 0xFFFFFFFF.toInt()))
        interval = EditText(this).apply { setText(QueueStore.interval(this@MainActivity).toString()); inputType = 2; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFAAAAAA.toInt()); setHint("مثلاً 3") }
        body.addView(interval, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 54))
        body.addView(button("ذخیره فاصله و فعال‌سازی زمان‌بندی") {
            val h = interval.text.toString().toLongOrNull()?.coerceIn(1, 168) ?: 3L
            QueueStore.setInterval(this, h)
            if (QueueStore.all(this).isEmpty()) Toast.makeText(this, "ابتدا ویدئو به صف اضافه کن.", Toast.LENGTH_LONG).show()
            else { QueueStore.all(this).firstOrNull { it.status == "در صف" }?.let { QueueStore.setPending(this, null) }; ScheduleWorker.scheduleNext(this, h); Toast.makeText(this, "زمان‌بندی فعال شد.", Toast.LENGTH_SHORT).show() }
        })
        body.addView(button("فعال‌سازی دسترس‌پذیری برای کنترل آپارات") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        body.addView(button("فعال‌سازی دسترسی اعلان‌ها برای تشخیص آپلود") { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) })
        body.addView(button("بازکردن تنظیمات باتری برنامه") { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })
        body.addView(text("صف انتشار", 20, 0xFFFFFFFF.toInt()))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        body.addView(button("توقف زمان‌بندی") { WorkManager.getInstance(this).cancelUniqueWork("rasekh_next_publish"); Toast.makeText(this, "زمان‌بندی متوقف شد.", Toast.LENGTH_SHORT).show() })
        body.addView(text("نکته: برای اجرای خودکار، گوشی باید روشن و قفل آن باز باشد. اگر رابط آپارات یا گالری قابل شناسایی نباشد، برنامه متوقف می‌شود تا ویدئوی اشتباه منتشر نشود.", 13, 0xFFFFC66D.toInt()))
        scroll.addView(body); root.addView(scroll); setContentView(root); refreshList()
    }
    private fun refreshList() {
        list.removeAllViews()
        val items = QueueStore.all(this)
        if (items.isEmpty()) list.addView(text("هنوز ویدئویی اضافه نشده است.", 14, 0xFFBFC4D2.toInt()))
        items.forEachIndexed { index, item ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12, 12, 12, 12); setBackgroundColor(0xFF242630.toInt()) }
            row.addView(text("${index + 1}. ${item.caption.ifBlank { "بدون کپشن" }}", 16, 0xFFFFFFFF.toInt()))
            row.addView(text(item.status, 13, 0xFF8FD9B6.toInt()))
            row.addView(button("حذف از صف") { QueueStore.remove(this, item.id); refreshList() })
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(0, 8, 0, 8); list.addView(row, lp)
        }
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 10 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            selectedUri = uri
            val input = EditText(this).apply { hint = "کپشن این ویدئو"; setTextColor(0xFF111111.toInt()) }
            AlertDialog.Builder(this).setTitle("کپشن ویدئو").setView(input).setPositiveButton("افزودن به صف") { _, _ -> QueueStore.add(this, uri, input.text.toString()); refreshList() }.setNegativeButton("لغو", null).show()
        }
    }
    private fun text(s: String, size: Int, color: Int) = TextView(this).apply { text = s; textSize = size.toFloat(); setTextColor(color); setPadding(0, 10, 0, 10) }
    private fun button(label: String, action: () -> Unit) = Button(this).apply { text = label; isAllCaps = false; setOnClickListener { action() }; val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(0, 7, 0, 7); layoutParams = lp }
}
