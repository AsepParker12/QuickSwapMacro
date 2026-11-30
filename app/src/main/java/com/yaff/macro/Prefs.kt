package com.yaff.macro

import android.content.Context

object Prefs {
    // kx,ky = slot pisau | wx,wy = slot senjata | fx,fy = tombol tembak asli | tx,ty = posisi tombol trigger
    // d1 = jeda setelah pisau | d2 = jeda setelah senjata | tap = lama tiap tap | gap = jeda auto-fire
    // mode: 0 tap sekali, 1 tahan selama ditekan, 2 auto-fire | size = ukuran trigger (dp)
    private val defaults = mapOf(
        "d1" to 60, "d2" to 60, "tap" to 30, "gap" to 60, "mode" to 1, "size" to 90
    )

    private fun sp(c: Context) = c.getSharedPreferences("macro", Context.MODE_PRIVATE)

    fun get(c: Context, k: String): Int = sp(c).getInt(k, defaults[k] ?: 0)

    fun put(c: Context, k: String, v: Int) {
        sp(c).edit().putInt(k, v).apply()
    }
}
