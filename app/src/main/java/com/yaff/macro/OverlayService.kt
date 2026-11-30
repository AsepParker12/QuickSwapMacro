package com.yaff.macro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku
import kotlin.math.hypot

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var injector: IInjector? = null

    private var panel: View? = null
    private var capture: View? = null
    private var macroOn = true

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            injector = if (binder != null && binder.pingBinder()) IInjector.Stub.asInterface(binder) else null
            if (injector != null) {
                pushConfig()
                toast("Shizuku tersambung")
            } else {
                toast("Gagal sambung Shizuku")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            injector = null
        }
    }

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(packageName, InjectorService::class.java.name))
            .daemon(false)
            .processNameSuffix("injector")
            .debuggable(false)
            .version(2)
    }

    private val labels = listOf(
        "Tap posisi slot PISAU",
        "Tap posisi slot SENJATA",
        "Tap TENGAH tombol TEMBAK",
        "Tap TEPI tombol TEMBAK (pinggir lingkarannya)"
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startFg()
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            Shizuku.bindUserService(userServiceArgs, conn)
        } else {
            toast("Shizuku belum siap")
        }
        showPanel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        try {
            injector?.setEnabled(false)
        } catch (_: Throwable) {
        }
        try {
            Shizuku.unbindUserService(userServiceArgs, conn, true)
        } catch (_: Throwable) {
        }
        remove(panel)
        remove(capture)
        super.onDestroy()
    }

    // ---------- helpers ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun toast(t: String) {
        main.post { Toast.makeText(applicationContext, t, Toast.LENGTH_SHORT).show() }
    }

    private fun remove(v: View?) {
        if (v == null) return
        try {
            wm.removeView(v)
        } catch (_: Throwable) {
        }
    }

    private fun params(w: Int, h: Int, x: Int, y: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_SPLIT_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun startFg() {
        val ch = "macro"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(ch, "Macro", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("QuickSwap Macro aktif")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun pushConfig() {
        val inj = injector ?: return
        val c = intArrayOf(
            Prefs.get(this, "kx"), Prefs.get(this, "ky"),
            Prefs.get(this, "wx"), Prefs.get(this, "wy"),
            Prefs.get(this, "fx"), Prefs.get(this, "fy"),
            Prefs.get(this, "frx"), Prefs.get(this, "fry"),
            Prefs.get(this, "rad"),
            Prefs.get(this, "d1"), Prefs.get(this, "d2"),
            Prefs.get(this, "tap"), Prefs.get(this, "mode"), Prefs.get(this, "gap")
        )
        try {
            inj.configure(c)
            inj.setEnabled(macroOn)
        } catch (e: Throwable) {
            toast("Error: ${e.message}")
        }
    }

    // ---------- panel kontrol ----------

    private fun showPanel() {
        val lp = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, dp(8), dp(8))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xCC222222.toInt())
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }

        fun btn(t: String, click: (TextView) -> Unit) = TextView(this).apply {
            text = t
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { click(this) }
        }

        val handle = btn("☰") {}
        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - tx).toInt()
                    lp.y = sy + (e.rawY - ty).toInt()
                    try {
                        wm.updateViewLayout(row, lp)
                    } catch (_: Throwable) {
                    }
                }
            }
            true
        }

        row.addView(handle)
        row.addView(btn("ATUR") { startCapture(0) })
        row.addView(btn("MACRO: ON") { self ->
            macroOn = !macroOn
            self.text = if (macroOn) "MACRO: ON" else "MACRO: OFF"
            try {
                injector?.setEnabled(macroOn)
            } catch (_: Throwable) {
            }
        })
        row.addView(btn("X") { stopSelf() })

        wm.addView(row, lp)
        panel = row
    }

    // ---------- atur posisi ----------

    private fun startCapture(i: Int) {
        remove(capture)
        capture = null
        if (i >= labels.size) {
            pushConfig()
            toast("Posisi tersimpan")
            return
        }
        var handled = false
        val v = TextView(this).apply {
            text = "(${i + 1}/${labels.size}) ${labels[i]}"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            setBackgroundColor(0x77000000)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN && !handled) {
                    handled = true
                    val sx = e.rawX.toInt()
                    val sy = e.rawY.toInt()
                    main.postDelayed({ handleCapture(i, sx, sy) }, 80)
                }
                true
            }
        }
        wm.addView(
            v,
            params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, 0, 0)
        )
        capture = v
    }

    private fun readRaw(): IntArray? {
        val inj = injector ?: return null
        return try {
            val r = inj.lastRaw()
            if (r[0] == 0 && r[1] == 0) null else r
        } catch (_: Throwable) {
            null
        }
    }

    private fun handleCapture(i: Int, sx: Int, sy: Int) {
        when (i) {
            0 -> {
                Prefs.put(this, "kx", sx)
                Prefs.put(this, "ky", sy)
            }
            1 -> {
                Prefs.put(this, "wx", sx)
                Prefs.put(this, "wy", sy)
            }
            2 -> {
                val raw = readRaw()
                if (raw == null) {
                    toast("Sentuhan tidak terbaca: ${statusOrEmpty()}")
                    startCapture(i)
                    return
                }
                Prefs.put(this, "fx", sx)
                Prefs.put(this, "fy", sy)
                Prefs.put(this, "frx", raw[0])
                Prefs.put(this, "fry", raw[1])
            }
            3 -> {
                val raw = readRaw()
                if (raw == null) {
                    toast("Sentuhan tidak terbaca: ${statusOrEmpty()}")
                    startCapture(i)
                    return
                }
                val dx = (raw[0] - Prefs.get(this, "frx")).toDouble()
                val dy = (raw[1] - Prefs.get(this, "fry")).toDouble()
                val rad = (hypot(dx, dy) * 1.15).toInt().coerceAtLeast(20)
                Prefs.put(this, "rad", rad)
            }
        }
        startCapture(i + 1)
    }

    private fun statusOrEmpty(): String = try {
        injector?.status() ?: "belum tersambung"
    } catch (_: Throwable) {
        "error"
    }
}
