package uz.clicker

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.TextView

val PROFILES = listOf("PvP", "Survival", "Building", "Custom")
val NAMES = listOf("URISH", "QO'YISH")
val COLORS = listOf(0xFFE53935.toInt(), 0xFF43A047.toInt())
val PURPLE = 0xFF7C4DFF.toInt()

/** Barcha koordinatalar 0..1, haqiqiy ekranga nisbatan. t = bosish nuqtasi, p = suzuvchi tugma */
data class Btn(var tx: Float, var ty: Float, var px: Float, var py: Float, var ms: Int, var size: Int,
    var alpha: Int, var locked: Boolean, var on: Boolean)

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.screen() = android.graphics.Point().also {
    @Suppress("DEPRECATION")
    getSystemService(android.hardware.display.DisplayManager::class.java)
        .getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealSize(it)
}

fun TextView.round(color: Int) {
    gravity = Gravity.CENTER
    textSize = 11f
    setTextColor(Color.WHITE)
    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
}

class Cfg(c: Context) {
    private val p = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)
    var profile: String
        get() = p.getString("profile", "PvP")!!
        set(v) = p.edit().putString("profile", v).apply()
    var hold: Boolean
        get() = p.getBoolean("hold", false)
        set(v) = p.edit().putBoolean("hold", v).apply()

    fun load(i: Int): Btn {
        val k = "$profile.$i."
        return Btn(p.getFloat(k + "tx", if (i == 0) .75f else .87f), p.getFloat(k + "ty", .6f),
            p.getFloat(k + "px", if (i == 0) .12f else .22f), p.getFloat(k + "py", .35f),
            p.getInt(k + "ms", 100), p.getInt(k + "size", 64), p.getInt(k + "alpha", 80),
            p.getBoolean(k + "locked", false), p.getBoolean(k + "on", true))
    }

    fun save(i: Int, b: Btn) {
        val k = "$profile.$i."
        p.edit().putFloat(k + "tx", b.tx).putFloat(k + "ty", b.ty).putFloat(k + "px", b.px).putFloat(k + "py", b.py)
            .putInt(k + "ms", b.ms).putInt(k + "size", b.size).putInt(k + "alpha", b.alpha)
            .putBoolean(k + "locked", b.locked).putBoolean(k + "on", b.on).apply()
    }
}
