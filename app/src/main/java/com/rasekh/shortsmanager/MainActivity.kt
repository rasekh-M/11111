package com.rasekh.shortsmanager

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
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
import java.util.Calendar

class MainActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var interval: EditText
    private var startHour = 10
    private var startMinute = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notify.channel(this)
        if (Build.VERSION.SDK_INT >= 33) ActivityCompat.requestPermissions(
            this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 22
        )
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 20)
            setBackgroundColor(0xFF101116.toInt())
        }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(text("RASEKH SHORTS 2.0", 25, 0xFFFFFFFF.toInt(), true))
        body.addView(text("مدیریت گروهی صف انتشار ویدئوهای آپارات", 15, 0xFFBFC4D2.toInt()))

        body.addView(button("＋ انتخاب چند ویدئو از گالری") {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(i, 10)
        })

        body.addView(text("فاصله بین انتشارها (ساعت)", 14, 0xFFFFFFFF.toInt()))
        interval = EditText(this).apply {
            setText(QueueStore.interval(this@MainActivity).toString())
            inputType = 2
            setTextColor(0xFFFFFFFF.toInt())
            setHint("مثلاً 3")
        }
        body.addView(interval, ViewGroup.LayoutParams(-1, 54))

        body.addView(button("انتخاب ساعت شروع انتشار") {
            TimePickerDialog(this, { _, h, m ->
                startHour = h; startMinute = m
                Toast.makeText(this, "ساعت شروع: %02d:%02d".format(h, m), Toast.LENGTH_SHORT).show()
            }, startHour, startMinute, true).show()
        })

        body.addView(button("زمان‌بندی گروهی همه ویدئوها") {
            val hours = interval.text.toString().toLongOrNull()?.coerceIn(1, 168) ?: 3L
            QueueStore.setInterval(this, hours)
            val now = Calendar.getInstance()
            val first = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, startHour)
                set(Calendar.MINUTE, startMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
            }
            QueueStore.scheduleAll(this, first.timeInMillis, hours)
            ScheduleWorker.scheduleNext(this)
            Toast.makeText(this, "زمان‌بندی گروهی ذخیره شد.", Toast.LENGTH_LONG).show()
            refreshList()
        })

        body.addView(button("آپلود فوری ویدئوی بعدی") { ScheduleWorker.scheduleNow(this) })
        body.addView(button("فعال‌سازی دسترس‌پذیری") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        body.addView(button("فعال‌سازی دسترسی اعلان‌ها") { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) })
        body.addView(button("تنظیمات باتری برنامه") { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })

        body.addView(text("صف انتشار", 20, 0xFFFFFFFF.toInt(), true))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        body.addView(button("توقف زمان‌بندی") {
            WorkManager.getInstance(this).cancelUniqueWork("rasekh_next_publish")
            Toast.makeText(this, "زمان‌بندی متوقف شد.", Toast.LENGTH_SHORT).show()
        })
        body.addView(text(
            "برای ادامه خودکار پس از بازکردن قفل، دسترسی دسترس‌پذیری لازم است. برنامه الگوی قفل را ذخیره یا وارد نمی‌کند. زمان اجرای پس‌زمینه ممکن است به‌دلیل محدودیت‌های اندروید کمی جابه‌جا شود.",
            13, 0xFFFFC66D.toInt()
        ))
        scroll.addView(body); root.addView(scroll); setContentView(root); refreshList()
    }

    private fun onVideosPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uris.forEach { uri ->
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        }
        val choices = arrayOf("یک کپشن مشترک برای همه", "کپشن جداگانه برای هر ویدئو")
        AlertDialog.Builder(this).setTitle("${uris.size} ویدئو انتخاب شد")
            .setItems(choices) { _, which ->
                if (which == 0) {
                    val input = EditText(this).apply { hint = "کپشن مشترک" }
                    AlertDialog.Builder(this).setTitle("کپشن مشترک").setView(input)
                        .setPositiveButton("افزودن به صف") { _, _ ->
                            QueueStore.addMany(this, uris, List(uris.size) { input.text.toString() })
                            refreshList()
                        }.setNegativeButton("لغو", null).show()
                } else askCaptionForEach(uris, 0, mutableListOf())
            }.setNegativeButton("لغو", null).show()
    }

    private fun askCaptionForEach(uris: List<Uri>, index: Int, captions: MutableList<String>) {
        if (index >= uris.size) {
            QueueStore.addMany(this, uris, captions)
            refreshList()
            return
        }
        val input = EditText(this).apply { hint = "کپشن ویدئوی ${index + 1} از ${uris.size}" }
        AlertDialog.Builder(this).setTitle("کپشن ویدئوی ${index + 1}").setView(input)
            .setPositiveButton(if (index == uris.lastIndex) "ثبت همه" else "بعدی") { _, _ ->
                captions += input.text.toString()
                askCaptionForEach(uris, index + 1, captions)
            }.setNegativeButton("لغو", null).show()
    }

    private fun refreshList() {
        list.removeAllViews()
        val items = QueueStore.all(this)
        if (items.isEmpty()) list.addView(text("هنوز ویدئویی اضافه نشده است.", 14, 0xFFBFC4D2.toInt()))
        items.forEachIndexed { index, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(12, 12, 12, 12)
                setBackgroundColor(0xFF242630.toInt())
            }
            row.addView(text("${index + 1}. ${item.caption.ifBlank { "بدون کپشن" }}", 15, 0xFFFFFFFF.toInt()))
            row.addView(text(item.status, 13, 0xFF8FD9B6.toInt()))
            if (item.scheduledAt > 0) row.addView(text("زمان: ${java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.scheduledAt))}", 12, 0xFFBFC4D2.toInt()))
            row.addView(button("حذف از صف") { QueueStore.remove(this, item.id); refreshList() })
            val lp = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 8, 0, 8) }
            list.addView(row, lp)
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 10 && resultCode == RESULT_OK && data != null) {
            val uris = mutableListOf<Uri>()
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri
            } ?: data.data?.let { uris += it }
            onVideosPicked(uris.distinct())
        }
    }

    private fun text(s: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size.toFloat(); setTextColor(color)
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.START; setPadding(0, 10, 0, 10)
        }

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label; isAllCaps = false; setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 7, 0, 7) }
        }
}
