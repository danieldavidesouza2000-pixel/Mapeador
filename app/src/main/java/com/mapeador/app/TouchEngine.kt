package com.mapeador.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper

/**
 * Motor de multitoque. Cada "dedo" tem um id. A cada quadro monta UM gesto com todos os
 * dedos ativos (continuando os traços anteriores), porque um gesto novo cancela os em andamento.
 */
class TouchEngine(private val service: AccessibilityService) {

    private class Ptr(var x: Float, var y: Float) {
        var tx = x
        var ty = y
        var stroke: GestureDescription.StrokeDescription? = null
        var releasing = false
        var frames = 0
        /** Reinício pendente: x, y, alvoX, alvoY. */
        var restart: FloatArray? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pointers = LinkedHashMap<Int, Ptr>()
    private var inFlight = false

    var frameMs = 16L
    var maxX = 1080f
    var maxY = 1920f

    private fun cx(v: Float) = v.coerceIn(0f, maxX - 1f)
    private fun cy(v: Float) = v.coerceIn(0f, maxY - 1f)

    fun has(id: Int): Boolean {
        val p = pointers[id] ?: return false
        return !p.releasing
    }

    fun targetOf(id: Int): FloatArray? {
        val p = pointers[id] ?: return null
        if (p.releasing) {
            val r = p.restart ?: return null
            return floatArrayOf(r[2], r[3])
        }
        return floatArrayOf(p.tx, p.ty)
    }

    fun down(id: Int, x: Float, y: Float) {
        val p = pointers[id]
        if (p == null) {
            pointers[id] = Ptr(cx(x), cy(y))
            pump()
        } else if (p.releasing) {
            p.restart = floatArrayOf(cx(x), cy(y), cx(x), cy(y))
        }
    }

    fun moveTo(id: Int, x: Float, y: Float) {
        val p = pointers[id] ?: return
        if (p.releasing) {
            val r = p.restart ?: return
            r[2] = cx(x)
            r[3] = cy(y)
        } else {
            p.tx = cx(x)
            p.ty = cy(y)
        }
    }

    fun moveBy(id: Int, dx: Float, dy: Float) {
        val t = targetOf(id) ?: return
        moveTo(id, t[0] + dx, t[1] + dy)
    }

    fun up(id: Int) {
        val p = pointers[id] ?: return
        p.releasing = true
        p.restart = null
        pump()
    }

    fun releaseAll() {
        for (p in pointers.values) {
            p.releasing = true
            p.restart = null
        }
        pump()
    }

    private fun resetAfterCancel() {
        val ids = pointers.keys.toList()
        for (id in ids) {
            val p = pointers[id] ?: continue
            if (p.releasing) {
                pointers.remove(id)
                val r = p.restart
                if (r != null) {
                    val np = Ptr(r[0], r[1])
                    np.tx = r[2]
                    np.ty = r[3]
                    pointers[id] = np
                }
            } else {
                p.stroke = null
                p.frames = 0
            }
        }
    }

    private fun pump() {
        try {
            pumpInner()
        } catch (e: Exception) {
            inFlight = false
            pointers.clear()
            CrashLog.write(service, "toque", e)
        }
    }

    private fun pumpInner() {
        if (inFlight || pointers.isEmpty()) return
        val dur = frameMs.coerceAtLeast(8L)
        val builder = GestureDescription.Builder()
        val finished = ArrayList<Int>()
        var added = 0
        for ((id, p) in pointers) {
            if (added >= 9) break
            val path = Path()
            path.moveTo(p.x, p.y)
            if (p.tx != p.x || p.ty != p.y) path.lineTo(p.tx, p.ty)
            val ending = p.releasing && p.frames >= 1
            val prev = p.stroke
            val stroke = if (prev == null) {
                GestureDescription.StrokeDescription(path, 0L, dur, !ending)
            } else {
                prev.continueStroke(path, 0L, dur, !ending)
            }
            p.stroke = stroke
            p.x = p.tx
            p.y = p.ty
            p.frames++
            builder.addStroke(stroke)
            added++
            if (ending) finished.add(id)
        }
        for (id in finished) {
            val p = pointers.remove(id) ?: continue
            val r = p.restart
            if (r != null) {
                val np = Ptr(r[0], r[1])
                np.tx = r[2]
                np.ty = r[3]
                pointers[id] = np
            }
        }
        inFlight = true
        val ok = service.dispatchGesture(builder.build(), object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                inFlight = false
                pump()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                inFlight = false
                resetAfterCancel()
                handler.postDelayed({ pump() }, 40)
            }
        }, null)
        if (!ok) {
            inFlight = false
            resetAfterCancel()
            handler.postDelayed({ pump() }, 50)
        }
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
        pointers.clear()
    }
}
