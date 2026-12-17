package uz.clicker

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku
import kotlin.concurrent.thread

object Touch {
    var status = "Ulanmagan"
        private set
    var onChange: () -> Unit = {}
    var onLost: () -> Unit = {}
    private var svc: ITouch? = null
    private var conn: ServiceConnection? = null
    private var args: Shizuku.UserServiceArgs? = null
    private var inited = false
    private val main = Handler(Looper.getMainLooper())
    val ready get() = svc != null

    private val beat = object : Runnable {
        override fun run() { if (send("9 0 0 0")) main.postDelayed(this, 1000) else lost() }
    }

    fun init(c: Context) {
        if (inited) return
        inited = true
        val app = c.applicationContext
        Shizuku.addBinderReceivedListenerSticky(Shizuku.OnBinderReceivedListener { connect(app) })
        Shizuku.addBinderDeadListener(Shizuku.OnBinderDeadListener { main.post { lost() } })
        Shizuku.addRequestPermissionResultListener(Shizuku.OnRequestPermissionResultListener { _, r ->
            if (r == PackageManager.PERMISSION_GRANTED) connect(app) else set("Ruxsat berilmadi")
        })
    }

    private fun set(s: String) { status = s; onChange() }

    /** Faqat bitta urinish: avtomatik qayta ulanish loopi yo'q */
    fun connect(c: Context, ask: Boolean = false) {
        if (conn != null) return
        if (!Shizuku.pingBinder()) return set("Shizuku ishlamayapti")
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            if (ask) Shizuku.requestPermission(1)
            return set("Shizuku ruxsati kerak")
        }
        val path = c.applicationInfo.nativeLibraryDir + "/libtouchd.so"
        val a = Shizuku.UserServiceArgs(ComponentName(c.packageName, TouchService::class.java.name))
            .daemon(false).processNameSuffix("touch").version(4)
        val sc = object : ServiceConnection {
            override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
                val s = ITouch.Stub.asInterface(b)
                val me = this
                thread {
                    val r = try { s.start(path) } catch (e: Exception) { "ERR ${e.message}" }
                    main.post {
                        if (conn === me) {
                            if (r == "OK") { svc = s; set("Tayyor"); beat.run() } else { disconnect(); set(r) }
                        }
                    }
                }
            }
            override fun onServiceDisconnected(n: ComponentName?) { lost() }
        }
        conn = sc
        args = a
        set("Ulanmoqda…")
        try {
            Shizuku.bindUserService(a, sc)
        } catch (e: Exception) {
            conn = null
            args = null
            set("Ulanish xatosi: ${e.message ?: "noma'lum"}")
        }
    }

    fun send(line: String): Boolean = try { svc?.send(line) == true } catch (e: Exception) { false }

    fun disconnect() {
        main.removeCallbacks(beat)
        send("q")
        val a = args
        val s = conn
        svc = null
        conn = null
        if (a != null && s != null) try { Shizuku.unbindUserService(a, s, true) } catch (e: Exception) { }
        set("Ulanmagan")
    }

    private fun lost() {
        if (conn == null) return
        onLost()
        disconnect()
        set("Uzildi. Qayta ulang")
    }
}
