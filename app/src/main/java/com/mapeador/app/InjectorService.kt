package com.mapeador.app

import android.os.Binder
import android.os.Parcel
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.lang.reflect.Method

/**
 * Roda DENTRO do processo do Shizuku (com permissão de shell).
 * Recebe eventos de toque por Binder e injeta no sistema.
 * Código 1 = evento de toque, código 2 = autoteste.
 */
class InjectorService : Binder() {

    private var target: Any? = null
    private var inject: Method? = null
    private var lastError = ""

    init {
        setup()
    }

    private fun setup() {
        val names = listOf(
            "android.hardware.input.InputManagerGlobal",
            "android.hardware.input.InputManager"
        )
        for (name in names) {
            try {
                val c = Class.forName(name)
                val inst = c.getMethod("getInstance").invoke(null)
                val m = c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                target = inst
                inject = m
                return
            } catch (e: Throwable) {
                lastError = "$name: $e"
            }
        }
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            1 -> {
                handleEvent(data)
                return true
            }
            2 -> {
                reply?.writeString(if (inject != null) "injeção OK" else "injeção FALHOU: $lastError")
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    private fun handleEvent(data: Parcel) {
        val downTime = data.readLong()
        val action = data.readInt()
        val n = data.readInt()
        val props = Array(n) { MotionEvent.PointerProperties() }
        val coords = Array(n) { MotionEvent.PointerCoords() }
        for (i in 0 until n) {
            props[i].id = data.readInt()
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER
            coords[i].x = data.readFloat()
            coords[i].y = data.readFloat()
            coords[i].pressure = 1f
            coords[i].size = 1f
        }
        val ev = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, n,
            props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            inject?.invoke(target, ev, 0)
        } catch (e: Throwable) {
            lastError = e.toString()
        } finally {
            ev.recycle()
        }
    }
}
