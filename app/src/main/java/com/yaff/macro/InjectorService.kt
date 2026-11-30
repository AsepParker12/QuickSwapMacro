package com.yaff.macro

import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.lang.reflect.Method
import java.util.StringTokenizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Jalan di proses shell (lewat Shizuku UserService).
 * 1. Membaca sentuhan layar asli lewat `getevent` untuk mendeteksi jari di tombol tembak.
 * 2. Meng-inject tap (pisau, senjata, tembak) lewat IInputManager.injectInputEvent.
 */
class InjectorService : IInjector.Stub() {

    private val manager: Any
    private val injectMethod: Method
    private val setSource: Method
    private var downTime = 0L

    private val exec = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    @Volatile private var conf = IntArray(14)
    @Volatile private var active = false
    @Volatile private var fireHeld = false
    @Volatile private var lastX = 0
    @Volatile private var lastY = 0
    @Volatile private var statusText = "menunggu sentuhan pertama"
    @Volatile private var proc: Process? = null

    init {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "input") as IBinder
        val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
        manager = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        injectMethod = Class.forName("android.hardware.input.IInputManager")
            .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        setSource = InputEvent::class.java.getMethod("setSource", Int::class.javaPrimitiveType)
        startWatcher()
    }

    // ---------- inject ----------

    private fun send(action: Int, x: Int, y: Int) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val ev = MotionEvent.obtain(
            downTime, now, action, x.toFloat(), y.toFloat(),
            1f, 1f, 0, 1f, 1f, 0, 0
        )
        setSource.invoke(ev, InputDevice.SOURCE_TOUCHSCREEN)
        injectMethod.invoke(manager, ev, 0) // 0 = INJECT_INPUT_EVENT_MODE_ASYNC
        ev.recycle()
    }

    // ---------- baca sentuhan asli ----------

    private fun startWatcher() {
        val t = Thread {
            try {
                val p = ProcessBuilder("getevent", "-l").redirectErrorStream(true).start()
                proc = p
                val reader = p.inputStream.bufferedReader()
                val xs = IntArray(16)
                val ys = IntArray(16)
                val on = BooleanArray(16)
                var slot = 0
                var fresh = -1
                var dev: String? = null
                var inside = false

                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.contains("denied")) {
                        statusText = line.trim()
                        continue
                    }
                    val tk = StringTokenizer(line)
                    if (tk.countTokens() < 4) continue
                    val d = tk.nextToken()
                    tk.nextToken() // EV_ABS / EV_SYN / EV_KEY
                    val code = tk.nextToken()
                    val v = tk.nextToken()
                    if (!d.startsWith("/dev/")) continue

                    if (dev == null && code == "ABS_MT_POSITION_X") dev = d
                    if (d != dev) continue

                    val value = v.toLongOrNull(16)?.toInt() ?: continue

                    when (code) {
                        "ABS_MT_SLOT" -> {
                            slot = value.coerceIn(0, 15)
                        }
                        "ABS_MT_TRACKING_ID" -> {
                            if (value == -1) {
                                on[slot] = false
                            } else {
                                on[slot] = true
                                fresh = slot
                            }
                        }
                        "ABS_MT_POSITION_X" -> {
                            xs[slot] = value
                        }
                        "ABS_MT_POSITION_Y" -> {
                            ys[slot] = value
                        }
                        "SYN_REPORT" -> {
                            statusText = "ok"
                            if (fresh >= 0) {
                                lastX = xs[fresh]
                                lastY = ys[fresh]
                                fresh = -1
                            }
                            val c = conf
                            val rad = c[8]
                            var now = false
                            if (active && rad > 0) {
                                val r2 = rad.toLong() * rad
                                for (i in 0 until 16) {
                                    if (!on[i]) continue
                                    val dx = (xs[i] - c[6]).toLong()
                                    val dy = (ys[i] - c[7]).toLong()
                                    if (dx * dx + dy * dy <= r2) now = true
                                }
                            }
                            if (now && !inside) {
                                inside = true
                                fireHeld = true
                                onFireDown()
                            } else if (!now && inside) {
                                inside = false
                                fireHeld = false
                            }
                        }
                    }
                }
                statusText = "getevent berhenti"
            } catch (e: Throwable) {
                statusText = "getevent gagal: ${e.message}"
            }
        }
        t.isDaemon = true
        t.start()
    }

    // ---------- macro ----------

    private fun onFireDown() {
        if (!busy.compareAndSet(false, true)) return
        val c = conf
        exec.execute {
            try {
                val tapMs = c[11].coerceAtLeast(10)
                tap(c[0], c[1], tapMs)
                Thread.sleep(c[9].toLong())
                tap(c[2], c[3], tapMs)
                Thread.sleep(c[10].toLong())
                when (c[12]) {
                    0 -> {
                        // swap saja
                    }
                    1 -> {
                        if (fireHeld) {
                            send(MotionEvent.ACTION_DOWN, c[4], c[5])
                            try {
                                while (fireHeld) Thread.sleep(10)
                            } finally {
                                send(MotionEvent.ACTION_UP, c[4], c[5])
                            }
                        }
                    }
                    else -> {
                        val gap = c[13].toLong().coerceAtLeast(10)
                        while (fireHeld) {
                            tap(c[4], c[5], tapMs)
                            Thread.sleep(gap)
                        }
                    }
                }
            } catch (e: Throwable) {
                statusText = "macro error: ${e.message}"
            } finally {
                busy.set(false)
            }
        }
    }

    // ---------- AIDL ----------

    override fun destroy() {
        try {
            proc?.destroy()
        } catch (_: Throwable) {
        }
        exitProcess(0)
    }

    override fun down(x: Int, y: Int) {
        send(MotionEvent.ACTION_DOWN, x, y)
    }

    override fun up(x: Int, y: Int) {
        send(MotionEvent.ACTION_UP, x, y)
    }

    override fun tap(x: Int, y: Int, holdMs: Int) {
        send(MotionEvent.ACTION_DOWN, x, y)
        Thread.sleep(holdMs.toLong())
        send(MotionEvent.ACTION_UP, x, y)
    }

    override fun configure(c: IntArray?) {
        if (c != null && c.size >= 14) conf = c.copyOf()
    }

    override fun setEnabled(on: Boolean) {
        active = on
    }

    override fun lastRaw(): IntArray = intArrayOf(lastX, lastY)

    override fun status(): String = statusText
}
