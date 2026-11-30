package com.yaff.macro

import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.lang.reflect.Method
import kotlin.system.exitProcess

/**
 * Jalan di proses shell (lewat Shizuku UserService), jadi boleh inject touch event ke sistem.
 * Pendekatan sama seperti scrcpy: IInputManager.injectInputEvent lewat reflection.
 */
class InjectorService : IInjector.Stub() {

    private val manager: Any
    private val injectMethod: Method
    private val setSource: Method
    private var downTime = 0L

    init {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "input") as IBinder
        val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
        manager = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        injectMethod = Class.forName("android.hardware.input.IInputManager")
            .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        setSource = InputEvent::class.java.getMethod("setSource", Int::class.javaPrimitiveType)
    }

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

    override fun destroy() {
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
}
