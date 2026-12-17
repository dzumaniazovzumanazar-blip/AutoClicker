package uz.clicker

import android.accessibilityservice.AccessibilityService
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*
import kotlin.math.hypot

class ClickService : AccessibilityService() {
    companion object {
        var instance: ClickService? = null
        private val ALLOWED = setOf("com.mojang.minecraftpe", "com.samsung.android.game.gametools", "com.samsung.android.game.gos")
    }

    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var btns = listOf<Btn>()
    private val overlays = mutableListOf<View>()
    private val views = arrayOfNulls<TextView>(2)
    private val active = mutableSetOf<Int>()
    private var shown = true
    private var minimized = false
    private var receiverRegistered = false
    private var menuX = 20
    private var menuY = 40
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { stopAll(); Touch.disconnect() }
    }

    override fun onServiceConnected() {
        instance = this
        Touch.init(this)
        Touch.onLost = { stopAll(); toast("Shizuku uzildi") }
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
            }
            receiverRegistered = true
        }
        show()
    }

    // ---------- Oynalar ----------
    fun show() {
        removeViews()
        shown = true
        val cfg = Cfg(this)
        btns = List(2) { cfg.load(it) }
        val s = screen()
        for (i in 0..1) {
            val b = btns[i]
            if (!b.on) continue
            val side = dp(b.size)
            val lp = params(side, side)
            lp.x = (b.px * s.x - side / 2f).toInt()
            lp.y = (b.py * s.y - side / 2f).toInt()
            val v = TextView(this).apply { round(COLORS[i]) }
            views[i] = v
            touch(v, v, lp, { !btns[i].locked }, { toggle(i) }, i) {
                val now = screen()
                btns[i].px = ((lp.x + side / 2f) / now.x).coerceIn(0f, 1f)
                btns[i].py = ((lp.y + side / 2f) / now.y).coerceIn(0f, 1f)
                Cfg(this).save(i, btns[i])
            }
            add(v, lp)
        }
        menu()
        mark()
    }

    private fun menu() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lp = params(-2, -2)
        lp.x = menuX
        lp.y = menuY
        fun item(t: String, drag: Boolean, tap: () -> Unit) {
            val v = TextView(this).apply { text = t; round(PURPLE) }
            touch(v, box, lp, { drag }, tap) { menuX = lp.x; menuY = lp.y }
            box.addView(v, dp(44), dp(44))
        }
        item("✥", true) { minimized = !minimized; show() }
        if (!minimized) {
            item("STOP", false) { stopAll() }
            item(if (btns.all { it.locked }) "🔒" else "🔓", false) {
                val lock = !btns.all { it.locked }
                btns.forEachIndexed { i, b -> b.locked = lock; Cfg(this).save(i, b) }
                show()
            }
            item("✕", false) { hide() }
        }
        add(box, lp)
    }

    private fun params(wd: Int, ht: Int) = WindowManager.LayoutParams(wd, ht,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SPLIT_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
    }

    private fun add(v: View, lp: WindowManager.LayoutParams) {
        try { wm.addView(v, lp); overlays.add(v) }
        catch (e: RuntimeException) { stopAll(); toast("Suzuvchi tugma ochilmadi") }
    }

    private fun removeViews() {
        if (Cfg(this).hold) stopAll()
        overlays.forEach { try { wm.removeView(it) } catch (e: IllegalArgumentException) { } }
        overlays.clear()
        views.fill(null)
    }

    private fun touch(v: View, window: View, lp: WindowManager.LayoutParams, canDrag: () -> Boolean,
                      onTap: () -> Unit, btn: Int = -1, onDrag: () -> Unit) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        var dragging = false
        v.setOnTouchListener { _, e ->
            val hold = btn >= 0 && Cfg(this).hold
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; dragging = false
                    if (hold) start(btn)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (canDrag() && (dragging || hypot(e.rawX - sx, e.rawY - sy) > slop)) {
                        if (hold && !dragging) stop(btn)
                        dragging = true
                        lp.x = ox + (e.rawX - sx).toInt()
                        lp.y = oy + (e.rawY - sy).toInt()
                        wm.updateViewLayout(window, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (hold) stop(btn)
                    if (dragging) onDrag() else if (!hold) onTap()
                }
                MotionEvent.ACTION_CANCEL -> if (btn >= 0) stop(btn)
            }
            true
        }
    }

    // ---------- Holat ----------
    private fun toggle(i: Int) { if (i in active) stop(i) else start(i) }

    private fun start(i: Int) {
        if (!Touch.ready) { toast("Shizuku backend ulanmagan"); return }
        val d = getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val size = screen()
        if (size.x < size.y) { toast("Faqat landscape holatida ishlaydi"); return }
        val b = btns[i]
        if (covered(b.tx * size.x, b.ty * size.y)) { toast("Bosish nuqtasi tugma tagida"); return }
        // landscape -> sensorning tabiiy (portrait) koordinatasi
        val left = d.rotation == Surface.ROTATION_90
        val x = if (left) 1f - b.ty else b.ty
        val y = if (left) b.tx else 1f - b.tx
        if (Touch.send("$i ${b.ms} ${(x * 10000).toInt()} ${(y * 10000).toInt()}")) { active.add(i); mark() }
    }

    private fun stop(i: Int) {
        if (active.remove(i)) Touch.send("$i 0 0 0")
        mark()
    }

    private fun mark() {
        views.forEachIndexed { i, v ->
            if (v != null) {
                val on = i in active
                v.text = if (on) "■ STOP\n${NAMES[i]}" else NAMES[i]
                v.alpha = if (on) 1f else btns[i].alpha / 100f
                (v.background as? GradientDrawable)?.setStroke(if (on) dp(5) else 0, Color.WHITE)
            }
        }
    }

    fun stopAll() {
        active.toList().forEach { stop(it) }
    }

    fun hide() { stopAll(); shown = false; removeViews() }
    fun suspendUi() { stopAll(); removeViews() }
    fun restore() { if (shown) show() }
    fun reload() { stopAll(); restore() }

    // ---------- Yordamchi ----------
    private fun covered(x: Float, y: Float) = overlays.any {
        val o = IntArray(2)
        it.getLocationOnScreen(o)
        x >= o[0] && x <= o[0] + it.width && y >= o[1] && y <= o[1] + it.height
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    // ---------- Hayot sikli ----------
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        val pkg = e?.packageName?.toString() ?: return
        if (active.isNotEmpty() && pkg != packageName && pkg !in ALLOWED) stopAll()
    }
    override fun onInterrupt() { stopAll() }
    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        stopAll()
        if (overlays.isNotEmpty()) show()
    }
    private fun cleanup() {
        if (instance !== this) return
        stopAll(); removeViews(); Touch.disconnect(); Touch.onLost = {}
        if (receiverRegistered) {
            try { unregisterReceiver(screenOff) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        instance = null
    }
    override fun onUnbind(i: Intent?): Boolean { cleanup(); return super.onUnbind(i) }
    override fun onDestroy() { cleanup(); super.onDestroy() }
}
