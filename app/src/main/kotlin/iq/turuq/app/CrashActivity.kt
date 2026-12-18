package iq.turuq.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * شاشة تشخيص تظهر بدل إغلاق التطبيق فجأة: تعرض سبب الانهيار ليُنسخ أو يُرسل للمطوّر.
 * تعمل في عملية منفصلة (:crash) حتى تبقى حيّة بعد موت عملية التطبيق.
 */
class CrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = intent.getStringExtra("trace") ?: "لا يوجد تقرير"
        val pad = (16 * resources.displayMetrics.density).toInt()

        val title = TextView(this).apply {
            text = "توقف «طرق عراقنا» بسبب خطأ"
            textSize = 18f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }
        val hint = TextView(this).apply {
            text = "اضغط «نسخ» أو «مشاركة» ثم أرسل النص كاملاً للمطوّر."
            textSize = 13f; gravity = Gravity.CENTER
        }
        val copy = Button(this).apply {
            text = "نسخ التقرير"
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("crash", report))
                Toast.makeText(this@CrashActivity, "تم النسخ", Toast.LENGTH_SHORT).show()
            }
        }
        val share = Button(this).apply {
            text = "مشاركة"
            setOnClickListener {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
                startActivity(Intent.createChooser(i, "إرسال التقرير"))
            }
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            addView(copy); addView(share)
        }
        val body = TextView(this).apply {
            text = report; textSize = 11f; typeface = Typeface.MONOSPACE; setTextIsSelectable(true)
            layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
        }
        val scroll = ScrollView(this).apply { addView(body) }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            addView(title); addView(hint); addView(buttons)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }
}
