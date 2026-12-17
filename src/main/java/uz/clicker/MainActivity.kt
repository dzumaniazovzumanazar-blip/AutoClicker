package uz.clicker

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    override fun onResume() { super.onResume(); ClickService.instance?.stopAll()
        Touch.init(this); Touch.onChange = { build() }; Touch.connect(this); build() }
    override fun onPause() { Touch.onChange = {}; super.onPause() }

    private fun build() {
        val cfg = Cfg(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(24), dp(24), dp(24)) }
        fun btn(t: String, color: Int, f: () -> Unit) = box.addView(Button(this).apply {
            text = t; setTextColor(Color.WHITE); setBackgroundColor(color); setOnClickListener { f() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val dark = 0xFF2A2A35.toInt()
        btn(if (ClickService.instance == null) "Accessibility xizmatini yoqish" else "Xizmat yoqilgan ✓", PURPLE) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        btn("Shizuku: ${Touch.status} (ulanish)", dark) { Touch.connect(this, true) }
        btn("Shizuku ilovasini ochish", dark) {
            packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { startActivity(it) }
                ?: Toast.makeText(this, "Shizuku o'rnatilmagan", Toast.LENGTH_LONG).show()
        }
        btn("Virtual sensorni o'chirish", dark) { ClickService.instance?.stopAll(); Touch.disconnect() }
        btn(if (cfg.hold) "Rejim: Hold-to-Run" else "Rejim: Toggle", PURPLE) {
            cfg.hold = !cfg.hold; ClickService.instance?.reload(); build()
        }
        for (n in PROFILES) btn("Profil: $n", if (n == cfg.profile) PURPLE else dark) {
            cfg.profile = n; ClickService.instance?.reload(); build()
        }
        btn("Tugmalarni ko'rsatish", dark) { ClickService.instance?.show() }
        btn("Tugmalarni yashirish", dark) { ClickService.instance?.hide() }
        btn("Control Editor va sozlamalar", dark) { startActivity(Intent(this, EditorActivity::class.java)) }
        box.addView(TextView(this).apply {
            setTextColor(Color.LTGRAY)
            text = "\nHold-to-Run uchun tugmalarni qulflang.\n✥ surish yoki yig'ish.\nUlanayotganda ekranga tegmang."
        })
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(0xFF121218.toInt()); addView(box) })
    }
}
