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
import android.graphics.drawable.GradientDrawable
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    @Volatile private var pressed = false
    @Volatile private var injector: IInjector? = null

    private var panel: View? = null
    private var trigger: View? = null
    private var capture: View? = null
    private var triggerOn = true

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            injector = if (binder != null && binder.pingBinder()) IInjector.Stub.asInterface(binder) else null
            toast(if (injector != null) "Shizuku tersambung" else "Gagal sambung Shizuku")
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
            .version(1)
    }

    private val steps = listOf(
        Triple("Tap posisi slot PISAU", "kx", "ky"),
        Triple("Tap posisi slot SENJATA", "wx", "wy"),
        Triple("Tap posisi tombol TEMBAK asli", "fx", "fy"),
        Triple("Tap tempat menaruh tombol TRIGGER (jangan di atas 3 posisi tadi)", "tx", "ty")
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
        showTrigger()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        pressed = false
        try {
            Shizuku.unbindUserService(userServiceArgs, conn, true)
        } catch (_: Throwable) {
        }
        remove(panel); remove(trigger); remove(capture)
        exec.shutdownNow()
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
        row.addView(btn("TRIGGER: ON") { self ->
            triggerOn = !triggerOn
            self.text = if (triggerOn) "TRIGGER: ON" else "TRIGGER: OFF"
            if (triggerOn) showTrigger() else { remove(trigger); trigger = null }
        })
        row.addView(btn("X") { stopSelf() })

        wm.addView(row, lp)
        panel = row
    }

    // ---------- tombol trigger ----------

    private fun showTrigger() {
        remove(trigger)
        trigger = null
        if (!triggerOn) return

        val size = dp(Prefs.get(this, "size").coerceIn(40, 300))
        var cx = Prefs.get(this, "tx")
        var cy = Prefs.get(this, "ty")
        if (cx == 0 && cy == 0) {
            cx = (resources.displayMetrics.widthPixels * 0.8f).toInt()
            cy = (resources.displayMetrics.heightPixels * 0.6f).toInt()
        }

        val v = TextView(this).apply {
            text = "SWAP"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 12f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x99E53935.toInt())
                setStroke(dp(2), Color.WHITE)
            }
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        pressed = true
                        startMacro()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> pressed = false
                }
                true
            }
        }
        wm.addView(v, params(size, size, cx - size / 2, cy - size / 2))
        trigger = v
    }

    // ---------- macro ----------

    private fun startMacro() {
        val inj = injector
        if (inj == null) {
            toast("Shizuku belum tersambung")
            return
        }
        if (Prefs.get(this, "fx") == 0 || Prefs.get(this, "kx") == 0 || Prefs.get(this, "wx") == 0) {
            toast("Atur posisi dulu (tombol ATUR)")
            return
        }
        if (!busy.compareAndSet(false, true)) return

        val kx = Prefs.get(this, "kx"); val ky = Prefs.get(this, "ky")
        val wx = Prefs.get(this, "wx"); val wy = Prefs.get(this, "wy")
        val fx = Prefs.get(this, "fx"); val fy = Prefs.get(this, "fy")
        val d1 = Prefs.get(this, "d1").toLong()
        val d2 = Prefs.get(this, "d2").toLong()
        val tapMs = Prefs.get(this, "tap").coerceAtLeast(10)
        val gap = Prefs.get(this, "gap").toLong().coerceAtLeast(10)
        val mode = Prefs.get(this, "mode")

        exec.execute {
            try {
                inj.tap(kx, ky, tapMs)
                Thread.sleep(d1)
                inj.tap(wx, wy, tapMs)
                Thread.sleep(d2)
                when (mode) {
                    0 -> inj.tap(fx, fy, tapMs)
                    1 -> {
                        inj.down(fx, fy)
                        try {
                            while (pressed) Thread.sleep(10)
                        } finally {
                            inj.up(fx, fy)
                        }
                    }
                    else -> while (pressed) {
                        inj.tap(fx, fy, tapMs)
                        Thread.sleep(gap)
                    }
                }
            } catch (e: Exception) {
                toast("Error: ${e.message}")
            } finally {
                busy.set(false)
            }
        }
    }

    // ---------- atur posisi ----------

    private fun startCapture(i: Int) {
        remove(capture)
        capture = null
        if (i >= steps.size) {
            showTrigger()
            toast("Posisi tersimpan")
            return
        }
        val (label, kx, ky) = steps[i]
        val v = TextView(this).apply {
            text = "(${i + 1}/${steps.size}) $label"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            setBackgroundColor(0x77000000)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    Prefs.put(this@OverlayService, kx, e.rawX.toInt())
                    Prefs.put(this@OverlayService, ky, e.rawY.toInt())
                    main.post { startCapture(i + 1) }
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
}
