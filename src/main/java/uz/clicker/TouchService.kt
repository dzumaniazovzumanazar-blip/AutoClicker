package uz.clicker

import java.io.IOException
import java.util.concurrent.TimeUnit

/** Shizuku ichida shell (uid 2000) sifatida ishlaydi */
class TouchService : ITouch.Stub() {
    @Volatile private var proc: Process? = null

    override fun start(path: String): String = try {
        stop()
        val p = ProcessBuilder(path).redirectErrorStream(true).start()
        proc = p
        p.inputStream.bufferedReader().readLine() ?: "ERR backend chiqib ketdi"
    } catch (e: IOException) { "ERR ${e.message}" }

    override fun send(line: String): Boolean = try {
        val p = proc
        if (p == null || !p.isAlive) false
        else { p.outputStream.write("$line\n".toByteArray()); p.outputStream.flush(); true }
    } catch (e: IOException) { false }

    private fun stop() {
        val p = proc ?: return
        proc = null
        try { p.outputStream.close() } catch (e: IOException) { }
        if (!p.waitFor(1, TimeUnit.SECONDS)) p.destroyForcibly()
    }

    override fun destroy() { stop(); kotlin.system.exitProcess(0) }
}
