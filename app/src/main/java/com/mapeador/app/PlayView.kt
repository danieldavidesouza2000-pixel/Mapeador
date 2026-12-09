package com.mapeador.app

import android.content.Context
import android.view.MotionEvent
import android.view.View

/** Janela invisível em tela cheia que captura o mouse (pointer capture). */
class PlayView(
    ctx: Context,
    private val controller: PlayController,
    private val onLost: () -> Unit
) : View(ctx) {

    private var want = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setOnCapturedPointerListener { _, e ->
            handle(e)
            true
        }
    }

    fun setCapture(on: Boolean) {
        want = on
        if (on) {
            requestFocus()
            if (hasWindowFocus()) requestPointerCapture()
        } else {
            releasePointerCapture()
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && want) requestPointerCapture()
    }

    override fun onPointerCaptureChange(hasCapture: Boolean) {
        super.onPointerCaptureChange(hasCapture)
        if (!hasCapture && want) onLost()
    }

    private fun handle(e: MotionEvent) {
        try {
            handleInner(e)
        } catch (ex: Exception) {
            CrashLog.write(context, "mouse", ex)
        }
    }

    private fun handleInner(e: MotionEvent) {
        val action = e.actionMasked
        if (action == MotionEvent.ACTION_SCROLL) {
            controller.onScroll(e.getAxisValue(MotionEvent.AXIS_VSCROLL))
            return
        }
        controller.onMouseButtons(e.buttonState)
        if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_HOVER_MOVE) {
            var dx = e.x
            var dy = e.y
            for (i in 0 until e.historySize) {
                dx += e.getHistoricalX(i)
                dy += e.getHistoricalY(i)
            }
            if (dx != 0f || dy != 0f) controller.onMouseMove(dx, dy)
        }
    }
}
