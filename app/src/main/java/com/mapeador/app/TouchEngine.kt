package com.mapeador.app

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent

/** Multitoque via Shizuku: monta os eventos e manda para o InjectorService. */
class TouchEngine : TouchBackend {

    private class Slot(val id: Int, val pid: Int, var x: Float, var y: Float)

    private val handler = Handler(Looper.getMainLooper())
    private val slots = ArrayList<Slot>()
    private var downTime = 0L
    private var dirty = false
    private var scheduled = false

    var frameMs = 8L
    var maxX = 1080f
    var maxY = 1920f

    private fun cx(v: Float) = v.coerceIn(0f, maxX - 1f)
    private fun cy(v: Float) = v.coerceIn(0f, maxY - 1f)

    private fun find(id: Int): Slot? {
        for (s in slots) if (s.id == id) return s
        return null
    }

    private fun freePid(): Int {
        for (p in 0..9) {
            var used = false
            for (s in slots) if (s.pid == p) used = true
            if (!used) return p
        }
        return -1
    }

    private fun send(action: Int) {
        val n = slots.size
        val ids = IntArray(n) { slots[it].pid }
        val xs = FloatArray(n) { slots[it].x }
        val ys = FloatArray(n) { slots[it].y }
        ShizukuLink.send(downTime, action, ids, xs, ys)
    }

    override fun has(id: Int): Boolean = find(id) != null

    override fun targetOf(id: Int): FloatArray? {
        val s = find(id) ?: return null
        return floatArrayOf(s.x, s.y)
    }

    override fun down(id: Int, x: Float, y: Float) {
        if (find(id) != null) return
        val pid = freePid()
        if (pid < 0) return
        if (slots.isEmpty()) downTime = SystemClock.uptimeMillis()
        slots.add(Slot(id, pid, cx(x), cy(y)))
        val action = if (slots.size == 1) {
            MotionEvent.ACTION_DOWN
        } else {
            MotionEvent.ACTION_POINTER_DOWN or ((slots.size - 1) shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        }
        send(action)
    }

    override fun moveTo(id: Int, x: Float, y: Float) {
        val s = find(id) ?: return
        s.x = cx(x)
        s.y = cy(y)
        markDirty()
    }

    override fun moveBy(id: Int, dx: Float, dy: Float) {
        val s = find(id) ?: return
        s.x = cx(s.x + dx)
        s.y = cy(s.y + dy)
        markDirty()
    }

    override fun up(id: Int) {
        val idx = slots.indexOfFirst { it.id == id }
        if (idx < 0) return
        val action = if (slots.size == 1) {
            MotionEvent.ACTION_UP
        } else {
            MotionEvent.ACTION_POINTER_UP or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        }
        send(action)
        slots.removeAt(idx)
        if (slots.isEmpty()) dirty = false
    }

    private fun markDirty() {
        dirty = true
        if (!scheduled) {
            scheduled = true
            handler.postDelayed({
                scheduled = false
                flush()
            }, frameMs)
        }
    }

    private fun flush() {
        if (!dirty || slots.isEmpty()) return
        dirty = false
        send(MotionEvent.ACTION_MOVE)
    }

    override fun releaseAll() {
        handler.removeCallbacksAndMessages(null)
        scheduled = false
        dirty = false
        while (slots.isNotEmpty()) up(slots[slots.size - 1].id)
    }
}
