package com.yaff.macro

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var modeGroup: RadioGroup
    private val fields = linkedMapOf<String, EditText>()

    private val permListener =
        Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refresh() } }
    private val binderListener =
        Shizuku.OnBinderReceivedListener { runOnUiThread { refresh() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply { addView(col) })

        fun label(t: String) = TextView(this).apply {
            text = t
            setPadding(0, pad / 2, 0, 0)
        }

        fun button(t: String, f: () -> Unit) = Button(this).apply {
            text = t
            setOnClickListener { f() }
        }

        status = label("")
        col.addView(status)

        col.addView(button("Izin Shizuku") {
            if (Shizuku.pingBinder()) Shizuku.requestPermission(100) else toast("Jalankan Shizuku dulu")
        })
        col.addView(button("Izin tampil di atas app lain") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        })

        listOf(
            "d1" to "Jeda setelah ganti pisau (ms)",
            "d2" to "Jeda setelah ganti senjata (ms)",
            "tap" to "Lama tiap tap (ms)",
            "gap" to "Jeda auto-fire (ms)"
        ).forEach { (k, l) ->
            col.addView(label(l))
            val e = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(Prefs.get(this@MainActivity, k).toString())
            }
            fields[k] = e
            col.addView(e)
        }

        col.addView(label("Setelah swap"))
        modeGroup = RadioGroup(this)
        listOf(
            "Swap saja",
            "Lanjut tahan tembak sampai jari diangkat",
            "Auto-fire (tap berulang) sampai jari diangkat"
        ).forEachIndexed { i, t ->
            modeGroup.addView(RadioButton(this).apply {
                id = 100 + i
                text = t
            })
        }
        modeGroup.check(100 + Prefs.get(this, "mode").coerceIn(0, 2))
        col.addView(modeGroup)

        col.addView(button("Simpan & Mulai") { start() })
        col.addView(button("Hentikan") { stopService(Intent(this, OverlayService::class.java)) })

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addRequestPermissionResultListener(permListener)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeRequestPermissionResultListener(permListener)
        super.onDestroy()
    }

    private fun shizukuReady() =
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    private fun refresh() {
        val s = when {
            !Shizuku.pingBinder() -> "Shizuku: belum jalan. Buka app Shizuku lalu start."
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED ->
                "Shizuku: jalan, izin belum diberikan."
            else -> "Shizuku: siap."
        }
        val o = if (Settings.canDrawOverlays(this)) "Overlay: siap." else "Overlay: izin belum diberikan."
        status.text = "$s\n$o"
    }

    private fun start() {
        fields.forEach { (k, e) -> e.text.toString().toIntOrNull()?.let { Prefs.put(this, k, it) } }
        Prefs.put(this, "mode", (modeGroup.checkedRadioButtonId - 100).coerceIn(0, 2))

        if (!Settings.canDrawOverlays(this)) {
            toast("Beri izin overlay dulu")
            return
        }
        if (!shizukuReady()) {
            toast("Shizuku belum siap")
            return
        }
        // restart service supaya config baru terbaca
        stopService(Intent(this, OverlayService::class.java))
        startForegroundService(Intent(this, OverlayService::class.java))
        moveTaskToBack(true)
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
