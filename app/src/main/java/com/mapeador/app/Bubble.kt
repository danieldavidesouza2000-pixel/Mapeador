package com.mapeador.app

import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** Botão flutuante: toque para abrir o menu (Jogar/Parar, Editar, Ocultar). Arraste para mover. */
class Bubble(private val s: TouchService, private val wm: WindowManager) {

    private val d = s.resources.displayMetrics.density

    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = (12 * d).toInt()
        y = (120 * d).toInt()
    }

    private val root = LinearLayout(s)
    private val head = TextView(s)
    private val menu = LinearLayout(s)
    private val playItem = item("▶ Jogar") {
        if (s.playing) s.stopPlay() else s.startPlay()
        collapse()
    }
    private val editItem = item("✎ Editar") {
        s.openEditor()
        collapse()
    }
    private val hideItem = item("✕ Ocultar") { s.hideBubble() }

    private fun rounded(color: Int, r: Float, oval: Boolean = false) = GradientDrawable().apply {
        if (oval) shape = GradientDrawable.OVAL else cornerRadius = r * d
        setColor(color)
    }

    private fun item(label: String, onClick: () -> Unit) = TextView(s).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 13f
        val p = (10 * d).toInt()
        setPadding(p, p / 2, p, p / 2)
        background = rounded(0xEE14141A.toInt(), 10f)
        setOnClickListener { onClick() }
    }

    init {
        root.orientation = LinearLayout.VERTICAL
        menu.orientation = LinearLayout.VERTICAL
        menu.visibility = View.GONE
        head.text = "◉"
        head.textSize = 20f
        head.setTextColor(Color.WHITE)
        head.gravity = Gravity.CENTER
        head.alpha = 0.85f
        head.background = rounded(0xCCE5173F.toInt(), 0f, oval = true)

        val size = (44 * d).toInt()
        root.addView(head, LinearLayout.LayoutParams(size, size))
        for (v in listOf(playItem, editItem, hideItem)) {
            menu.addView(v, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() })
        }
        root.addView(menu)

        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        var moved = false
        head.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX
                    sy = e.rawY
                    ox = lp.x
                    oy = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - sx
                    val dy = e.rawY - sy
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    if (moved) {
                        lp.x = ox + dx.toInt()
                        lp.y = oy + dy.toInt()
                        wm.updateViewLayout(root, lp)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        menu.visibility = if (menu.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun collapse() {
        menu.visibility = View.GONE
    }

    fun refresh() {
        playItem.text = if (s.playing) "■ Parar" else "▶ Jogar"
        head.alpha = if (s.playing) 0.45f else 0.85f
    }

    fun show() {
        wm.addView(root, lp)
        refresh()
    }

    fun remove() {
        try {
            wm.removeView(root)
        } catch (e: Exception) {
        }
    }
}
