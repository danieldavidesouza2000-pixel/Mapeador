package com.mapeador.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.hypot

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private val ACCENT = 0xFFE5173F.toInt()
private val PANEL_BG = 0xF0121218.toInt()
private val BTN_BG = 0xFF2A2A33.toInt()

private class MaxHeightScroll(ctx: Context, private val maxH: Int) : ScrollView(ctx) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
    }
}

/** Editor em tela cheia: arraste os botões, toque para configurar. */
class EditorView(
    private val svc: TouchService,
    private val profile: Profile,
    private val w: Int,
    private val h: Int
) : FrameLayout(svc) {

    private val minDim = minOf(w, h)
    private val density = resources.displayMetrics.density

    var awaitingKey = false
        private set
    private var sel: Any? = null

    private val panelBox = LinearLayout(svc)
    private val panelScroll = MaxHeightScroll(svc, (h * 0.6f).toInt())
    private val canvas = WidgetCanvas()

    init {
        panelBox.orientation = LinearLayout.VERTICAL
        panelBox.setPadding(dp(14), dp(12), dp(14), dp(14))
        panelBox.background = rounded(PANEL_BG, 16)
        panelScroll.addView(panelBox, ViewGroup.LayoutParams(MATCH, WRAP))
        panelScroll.visibility = View.GONE

        addView(canvas, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(
            buildToolbar(),
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(8) }
        )
        val pw = minOf((w * 0.5f).toInt(), dp(380))
        addView(
            panelScroll,
            FrameLayout.LayoutParams(pw, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(12) }
        )
    }

    // ---------- helpers de UI ----------

    private fun dp(v: Int) = (v * density).toInt()

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * density
    }

    private fun button(label: String, active: Boolean = false, onClick: () -> Unit): TextView {
        val t = TextView(svc)
        t.text = label
        t.setTextColor(Color.WHITE)
        t.textSize = 13f
        t.gravity = Gravity.CENTER
        t.setPadding(dp(10), dp(8), dp(10), dp(8))
        t.background = rounded(if (active) ACCENT else BTN_BG, 8)
        t.setOnClickListener { onClick() }
        return t
    }

    private fun title(t: String): TextView {
        val tv = TextView(svc)
        tv.text = t
        tv.setTextColor(ACCENT)
        tv.textSize = 16f
        tv.setTypeface(null, Typeface.BOLD)
        return tv
    }

    private fun caption(t: String): TextView {
        val tv = TextView(svc)
        tv.text = t
        tv.setTextColor(0xFFBBBBBB.toInt())
        tv.textSize = 12f
        return tv
    }

    private fun row(vararg vs: View): View {
        val r = LinearLayout(svc)
        r.orientation = LinearLayout.HORIZONTAL
        for (v in vs) {
            r.addView(v, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        return r
    }

    private fun put(v: View) {
        panelBox.addView(v, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
    }

    private fun slider(
        label: String, lo: Float, hi: Float, value: Float,
        onChange: (Float) -> Unit
    ): View {
        val box = LinearLayout(svc)
        box.orientation = LinearLayout.VERTICAL
        val tv = TextView(svc)
        tv.setTextColor(Color.WHITE)
        tv.textSize = 13f
        tv.text = "$label: ${"%.2f".format(value)}"
        val sb = SeekBar(svc)
        sb.max = ((hi - lo) * 100).toInt()
        sb.progress = ((value - lo) * 100).toInt()
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = lo + progress / 100f
                tv.text = "$label: ${"%.2f".format(v)}"
                if (fromUser) onChange(v)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        box.addView(tv)
        box.addView(sb)
        return box
    }

    private fun stepper(label: String, value: Int, lo: Int, hi: Int, onChange: (Int) -> Unit): View {
        var cur = value
        val tv = TextView(svc)
        tv.setTextColor(Color.WHITE)
        tv.textSize = 14f
        tv.gravity = Gravity.CENTER
        tv.text = "$label: $cur"
        val minus = button("−") {
            if (cur > lo) {
                cur--
                tv.text = "$label: $cur"
                onChange(cur)
            }
        }
        val plus = button("+") {
            if (cur < hi) {
                cur++
                tv.text = "$label: $cur"
                onChange(cur)
            }
        }
        val r = LinearLayout(svc)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.addView(minus, LinearLayout.LayoutParams(dp(48), WRAP))
        r.addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f))
        r.addView(plus, LinearLayout.LayoutParams(dp(48), WRAP))
        return r
    }

    // ---------- barra superior ----------

    private fun buildToolbar(): View {
        val bar = LinearLayout(svc)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setPadding(dp(6), dp(6), dp(6), dp(6))
        bar.background = rounded(PANEL_BG, 14)
        fun add(label: String, action: () -> Unit) {
            bar.addView(
                button(label, false, action),
                LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(4), 0, dp(4), 0) }
            )
        }
        add("SAIR") {
            ProfileStore.save(svc, profile)
            svc.closeEditor()
        }
        add("ADICIONAR") {
            val nb = KeyButton(profile.nextId++, Trigger.NONE, Behavior.HOLD, 0.5f, 0.5f, 6)
            profile.buttons.add(nb)
            selectWidget(nb)
            awaitingKey = true
            refreshPanel()
        }
        add("SALVAR") {
            ProfileStore.save(svc, profile)
            toast("Salvo")
        }
        add("BACKUP") { showBackupPanel() }
        return bar
    }

    private fun toast(msg: String) {
        Toast.makeText(svc, msg, Toast.LENGTH_SHORT).show()
    }

    // ---------- painel lateral ----------

    private fun selectWidget(o: Any?) {
        if (sel !== o) {
            sel = o
            awaitingKey = false
            refreshPanel()
        } else if (o == null) {
            panelScroll.visibility = View.GONE
        }
        canvas.invalidate()
    }

    private fun refreshPanel() {
        panelBox.removeAllViews()
        when (val s = sel) {
            is KeyButton -> buildButtonPanel(s)
            is Stick -> buildStickPanel(s)
            is Aim -> buildAimPanel(s)
            else -> {
                panelScroll.visibility = View.GONE
                canvas.invalidate()
                return
            }
        }
        panelScroll.visibility = View.VISIBLE
        canvas.invalidate()
    }

    private fun mouseBtn(b: KeyButton, label: String, code: Int): View =
        button(label, b.trigger == code) {
            b.trigger = code
            awaitingKey = false
            refreshPanel()
        }

    private fun buildButtonPanel(b: KeyButton) {
        put(title("Configurar tecla"))
        put(button(
            if (awaitingKey) "Aperte uma tecla…" else "Tecla: ${Trigger.label(b.trigger)}  (trocar)",
            awaitingKey
        ) {
            awaitingKey = !awaitingKey
            refreshPanel()
        })
        put(caption("Ou use o mouse"))
        put(row(
            mouseBtn(b, "M1", Trigger.MOUSE_LEFT),
            mouseBtn(b, "M2", Trigger.MOUSE_RIGHT),
            mouseBtn(b, "M3", Trigger.MOUSE_MIDDLE),
            mouseBtn(b, "M4", Trigger.MOUSE_BACK),
            mouseBtn(b, "M5", Trigger.MOUSE_FORWARD)
        ))
        put(row(
            mouseBtn(b, "Roda ↑", Trigger.WHEEL_UP),
            mouseBtn(b, "Roda ↓", Trigger.WHEEL_DOWN)
        ))
        put(caption("Comportamento"))
        put(row(*Behavior.values().map { bh ->
            button(bh.label, b.behavior == bh) {
                b.behavior = bh
                refreshPanel()
            }
        }.toTypedArray()))
        put(stepper("Tamanho", b.size, 2, 14) {
            b.size = it
            canvas.invalidate()
        })
        put(row(button("Remover") {
            profile.buttons.remove(b)
            sel = null
            awaitingKey = false
            refreshPanel()
        }))
    }

    private fun buildStickPanel(s: Stick) {
        put(title("Movimento (W A S D)"))
        put(stepper("Raio", s.size, 3, 16) {
            s.size = it
            canvas.invalidate()
        })
    }

    private fun buildAimPanel(a: Aim) {
        put(title("Ajuste da visão"))
        put(slider("Sensibilidade X", 0.1f, 15f, profile.sensX) { profile.sensX = it })
        put(slider("Sensibilidade Y", 0.1f, 15f, profile.sensY) { profile.sensY = it })
        put(row(button(
            if (profile.fireSensEnabled) "Sens. ao atirar: LIGADO" else "Sens. ao atirar: desligado",
            profile.fireSensEnabled
        ) {
            profile.fireSensEnabled = !profile.fireSensEnabled
            refreshPanel()
        }))
        if (profile.fireSensEnabled) {
            put(slider("X durante o tiro", 0.1f, 15f, profile.sensFireX) { profile.sensFireX = it })
        }
        put(stepper("Área de giro", a.size, 3, 25) {
            a.size = it
            canvas.invalidate()
        })
        val opts = listOf(30, 45, 60, 90, 120)
        put(row(button("Taxa de toque: ${profile.frameHz} Hz") {
            profile.frameHz = opts[(opts.indexOf(profile.frameHz) + 1).mod(opts.size)]
            refreshPanel()
        }))
    }

    private fun showBackupPanel() {
        sel = null
        awaitingKey = false
        panelBox.removeAllViews()
        put(title("Backup"))
        put(row(
            button("Salvar backup") {
                val f = ProfileStore.backup(svc, profile)
                toast(if (f != null) "Backup em: ${f.absolutePath}" else "Falha ao salvar backup")
            },
            button("Restaurar backup") { svc.restoreBackup() }
        ))
        panelScroll.visibility = View.VISIBLE
        canvas.invalidate()
    }

    fun onKeyPicked(code: Int) {
        val b = sel as? KeyButton ?: return
        b.trigger = code
        awaitingKey = false
        refreshPanel()
    }

    // ---------- desenho e arrasto ----------

    private inner class WidgetCanvas : View(svc) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        private var dragging: Any? = null

        private fun outline(color: Int, selected: Boolean) {
            line.color = color
            line.strokeWidth = (if (selected) 3f else 2f) * density
        }

        private fun drawLabel(c: Canvas, t: String, x: Float, y: Float, maxSize: Float) {
            txt.textSize = minOf(14f * density, maxSize)
            c.drawText(t, x, y + txt.textSize * 0.35f, txt)
        }

        override fun onDraw(c: Canvas) {
            c.drawColor(0x55000000)

            val a = profile.aim
            val ax = a.x * w
            val ay = a.y * h
            val ar = Geo.aimR(a.size, minDim)
            fill.color = 0x22E5173F
            c.drawCircle(ax, ay, ar, fill)
            outline(if (sel === a) Color.WHITE else ACCENT, sel === a)
            c.drawCircle(ax, ay, ar, line)
            drawLabel(c, "VISÃO", ax, ay, ar * 0.5f)

            val s = profile.stick
            val sx = s.x * w
            val sy = s.y * h
            val sr = Geo.stickR(s.size, minDim)
            fill.color = 0x22FFFFFF
            c.drawCircle(sx, sy, sr, fill)
            outline(if (sel === s) Color.WHITE else 0xFFBBBBBB.toInt(), sel === s)
            c.drawCircle(sx, sy, sr, line)
            drawLabel(c, "MOVER", sx, sy, sr * 0.4f)
            drawLabel(c, Trigger.label(s.up), sx, sy - sr * 0.7f, sr * 0.3f)
            drawLabel(c, Trigger.label(s.down), sx, sy + sr * 0.7f, sr * 0.3f)
            drawLabel(c, Trigger.label(s.left), sx - sr * 0.7f, sy, sr * 0.3f)
            drawLabel(c, Trigger.label(s.right), sx + sr * 0.7f, sy, sr * 0.3f)

            for (b in profile.buttons) {
                val bx = b.x * w
                val by = b.y * h
                val br = Geo.btnR(b.size, minDim)
                fill.color = 0xCC101015.toInt()
                c.drawCircle(bx, by, br, fill)
                outline(if (sel === b) Color.WHITE else ACCENT, sel === b)
                c.drawCircle(bx, by, br, line)
                drawLabel(c, Trigger.label(b.trigger), bx, by, br * 0.8f)
            }
        }

        private fun hitTest(x: Float, y: Float): Any? {
            var best: Any? = null
            var bestD = Float.MAX_VALUE
            for (b in profile.buttons) {
                val d = hypot(x - b.x * w, y - b.y * h)
                val r = maxOf(Geo.btnR(b.size, minDim), 24f * density)
                if (d <= r && d < bestD) {
                    best = b
                    bestD = d
                }
            }
            if (best != null) return best
            val s = profile.stick
            if (hypot(x - s.x * w, y - s.y * h) <= maxOf(Geo.stickR(s.size, minDim), 24f * density)) return s
            val a = profile.aim
            if (hypot(x - a.x * w, y - a.y * h) <= Geo.aimR(a.size, minDim)) return a
            return null
        }

        private fun dragTo(o: Any, x: Float, y: Float) {
            val fx = (x / w).coerceIn(0.02f, 0.98f)
            val fy = (y / h).coerceIn(0.02f, 0.98f)
            when (o) {
                is KeyButton -> {
                    o.x = fx
                    o.y = fy
                }
                is Stick -> {
                    o.x = fx
                    o.y = fy
                }
                is Aim -> {
                    o.x = fx
                    o.y = fy
                }
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = hitTest(e.x, e.y)
                    selectWidget(dragging)
                }
                MotionEvent.ACTION_MOVE -> {
                    val d = dragging
                    if (d != null) {
                        dragTo(d, e.x, e.y)
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = null
            }
            return true
        }
    }
}
