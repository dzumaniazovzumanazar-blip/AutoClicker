package uz.clicker

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.*
import java.io.File

class EditorActivity : Activity() {
    private lateinit var cfg: Cfg
    private lateinit var btns: List<Btn>
    private lateinit var root: FrameLayout
    private lateinit var bg: ImageView
    private lateinit var tools: LinearLayout
    private val marks = mutableListOf<TextView>()
    private val targets = mutableListOf<TextView>()
    private var sel = 0
    private val real = Point()
    private val bgFile get() = File(filesDir, "bg.img")

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        cfg = Cfg(this)
        btns = List(2) { cfg.load(it) }
        root = FrameLayout(this).apply { setBackgroundColor(0xFF121218.toInt()) }
        bg = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = false }
        val s0 = screen()
        real.set(maxOf(s0.x, s0.y), minOf(s0.x, s0.y))
        root.addView(bg, FrameLayout.LayoutParams(real.x, real.y))
        loadBg()
        for (i in 0..1) { targets.add(marker(i, true)); marks.add(marker(i, false)) }
        tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xDD1E1E28.toInt()); setPadding(dp(10), dp(6), dp(10), dp(6)) }
        val scroll = ScrollView(this).apply { addView(tools) }
        root.addView(scroll, FrameLayout.LayoutParams(dp(260), -1))
        root.addView(Button(this).apply {
            text = "☰"
            setOnClickListener { scroll.visibility = if (scroll.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }, FrameLayout.LayoutParams(dp(56), dp(48), Gravity.TOP or Gravity.END))
        setContentView(root)
        drawTools()
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
    }

    private fun marker(i: Int, target: Boolean): TextView {
        val v = TextView(this).apply { text = if (target) "◎ " + NAMES[i] else NAMES[i]; round(COLORS[i]) }
        if (target) (v.background as GradientDrawable).setStroke(dp(3), Color.WHITE)
        v.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { sel = i; drawTools() }
            if (e.actionMasked == MotionEvent.ACTION_MOVE && !btns[i].locked) {
                val origin = IntArray(2)
                root.getLocationOnScreen(origin)
                val x = ((e.rawX - origin[0]) / real.x).coerceIn(0f, 1f)
                val y = ((e.rawY - origin[1]) / real.y).coerceIn(0f, 1f)
                if (target) { btns[i].tx = x; btns[i].ty = y } else { btns[i].px = x; btns[i].py = y }
                place()
            }
            true
        }
        val side = if (target) dp(44) else dp(btns[i].size)
        root.addView(v, side, side)
        return v
    }

    // Koordinata ildiz view'ga emas, haqiqiy ekranga nisbatan
    private fun place() {
        val o = IntArray(2)
        root.getLocationOnScreen(o)
        bg.x = -o[0].toFloat(); bg.y = -o[1].toFloat()
        fun put(v: View, x: Float, y: Float) {
            v.x = x * real.x - o[0] - v.width / 2f
            v.y = y * real.y - o[1] - v.height / 2f
        }
        btns.forEachIndexed { i, b ->
            put(targets[i], b.tx, b.ty)
            put(marks[i], b.px, b.py)
            marks[i].alpha = if (b.on) b.alpha / 100f else .2f
        }
    }

    private fun loadBg() {
        if (bgFile.exists()) bg.setImageBitmap(BitmapFactory.decodeFile(bgFile.path))
    }

    private fun button(t: String, f: () -> Unit) =
        tools.addView(Button(this).apply { text = t; setOnClickListener { f() } })

    private fun slider(name: String, lo: Int, hi: Int, v: Int, set: (Int) -> Unit) {
        val label = TextView(this).apply { text = "$name: $v"; setTextColor(Color.WHITE) }
        val bar = SeekBar(this)
        bar.max = hi - lo
        bar.progress = v - lo
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { set(p + lo); label.text = "$name: ${p + lo}" }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        tools.addView(label)
        tools.addView(bar)
    }

    private fun drawTools() {
        tools.removeAllViews()
        val b = btns[sel]
        button("Tanlangan: ${NAMES[sel]}") { sel = 1 - sel; drawTools() }
        slider("Interval (ms)", 50, 2000, b.ms) { b.ms = it }
        slider("Hajm", 40, 120, b.size) {
            b.size = it
            marks[sel].layoutParams = FrameLayout.LayoutParams(dp(it), dp(it))
        }
        slider("Shaffoflik (%)", 20, 100, b.alpha) { b.alpha = it; place() }
        button(if (b.locked) "Qulflangan (ochish)" else "Qulflash") { b.locked = !b.locked; drawTools() }
        button(if (b.on) "Yoqilgan (o'chirish)" else "O'chirilgan (yoqish)") { b.on = !b.on; drawTools(); place() }
        button("Screenshot tanlash") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1)
        }
        button("Fonni yashirish/ko'rsatish") { bg.visibility = if (bg.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE }
        button("Saqlash va chiqish") { finish() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        try {
            contentResolver.openInputStream(uri)?.use { input -> bgFile.outputStream().use { input.copyTo(it) } }
            loadBg()
        } catch (ex: java.io.IOException) {
            Toast.makeText(this, "Rasm ochilmadi", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        @Suppress("DEPRECATION")
        if (focus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onResume() { super.onResume(); ClickService.instance?.suspendUi() }

    override fun onPause() {
        super.onPause()
        btns.forEachIndexed { i, b -> cfg.save(i, b) }
        ClickService.instance?.restore()
    }
}
