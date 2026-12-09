package com.mapeador.app

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import kotlin.math.hypot
import kotlin.math.sqrt

/** Converte teclado e mouse em toques usando o TouchEngine. */
class PlayController(
    private val engine: TouchEngine,
    private val profile: Profile,
    private val w: Int,
    private val h: Int
) {
    private val handler = Handler(Looper.getMainLooper())
    private val minDim = minOf(w, h)
    private val pressed = HashSet<Int>()
    private val repeating = HashMap<Int, Runnable>()
    private var lastButtons = 0

    private val STICK = 10000
    private val AIM = 10001

    private val idleRelease = Runnable { engine.up(AIM) }

    private fun isStickKey(code: Int): Boolean {
        val s = profile.stick
        return code == s.up || code == s.down || code == s.left || code == s.right
    }

    private fun isMapped(code: Int): Boolean {
        if (isStickKey(code)) return true
        for (b in profile.buttons) if (b.trigger == code) return true
        return false
    }

    /** Retorna true se o gatilho está mapeado (e portanto deve ser consumido). */
    fun onTrigger(code: Int, down: Boolean, repeat: Int = 0): Boolean {
        val wasDown = pressed.contains(code)
        if (down) pressed.add(code) else pressed.remove(code)
        if (down == wasDown) return isMapped(code) // repetição automática da tecla

        var used = false
        if (isStickKey(code)) {
            used = true
            updateStick()
        }
        for (b in profile.buttons) {
            if (b.trigger != code) continue
            used = true
            when (b.behavior) {
                Behavior.HOLD -> if (down) engine.down(b.id, b.x * w, b.y * h) else engine.up(b.id)
                Behavior.TAP -> if (down) tap(b)
                Behavior.REPEAT -> if (down) startRepeat(b) else stopRepeat(b)
            }
        }
        return used
    }

    private fun tap(b: KeyButton) {
        engine.down(b.id, b.x * w, b.y * h)
        handler.postDelayed({ engine.up(b.id) }, 40)
    }

    private fun startRepeat(b: KeyButton) {
        stopRepeat(b)
        val r = object : Runnable {
            override fun run() {
                if (!pressed.contains(b.trigger)) return
                engine.down(b.id, b.x * w, b.y * h)
                handler.postDelayed({ engine.up(b.id) }, 35)
                handler.postDelayed(this, 80)
            }
        }
        repeating[b.id] = r
        handler.post(r)
    }

    private fun stopRepeat(b: KeyButton) {
        val r = repeating.remove(b.id) ?: return
        handler.removeCallbacks(r)
    }

    private fun updateStick() {
        val s = profile.stick
        val dx = (if (pressed.contains(s.right)) 1 else 0) - (if (pressed.contains(s.left)) 1 else 0)
        val dy = (if (pressed.contains(s.down)) 1 else 0) - (if (pressed.contains(s.up)) 1 else 0)
        if (dx == 0 && dy == 0) {
            engine.up(STICK)
            return
        }
        val len = sqrt((dx * dx + dy * dy).toFloat())
        val r = Geo.stickR(s.size, minDim)
        val cx = s.x * w
        val cy = s.y * h
        if (!engine.has(STICK)) engine.down(STICK, cx, cy)
        engine.moveTo(STICK, cx + dx / len * r, cy + dy / len * r)
    }

    /** Movimento relativo do mouse (câmera). */
    fun onMouseMove(dx: Float, dy: Float) {
        val a = profile.aim
        val acx = a.x * w
        val acy = a.y * h
        val r = Geo.aimR(a.size, minDim)
        val firing = pressed.contains(Trigger.MOUSE_LEFT)
        val sx = if (firing && profile.fireSensEnabled) profile.sensFireX else profile.sensX
        if (!engine.has(AIM)) engine.down(AIM, acx, acy)
        engine.moveBy(AIM, dx * sx, dy * profile.sensY)
        val t = engine.targetOf(AIM)
        if (t != null) {
            val ox = t[0] - acx
            val oy = t[1] - acy
            val d = hypot(ox, oy)
            if (d > r) {
                engine.moveTo(AIM, acx + ox / d * r, acy + oy / d * r)
                engine.up(AIM) // solta e recomeça do centro no próximo movimento
            }
        }
        handler.removeCallbacks(idleRelease)
        handler.postDelayed(idleRelease, 120)
    }

    fun onMouseButtons(state: Int) {
        val changed = state xor lastButtons
        if (changed == 0) return
        lastButtons = state
        check(MotionEvent.BUTTON_PRIMARY, Trigger.MOUSE_LEFT, state, changed)
        check(MotionEvent.BUTTON_SECONDARY, Trigger.MOUSE_RIGHT, state, changed)
        check(MotionEvent.BUTTON_TERTIARY, Trigger.MOUSE_MIDDLE, state, changed)
        check(MotionEvent.BUTTON_BACK, Trigger.MOUSE_BACK, state, changed)
        check(MotionEvent.BUTTON_FORWARD, Trigger.MOUSE_FORWARD, state, changed)
    }

    private fun check(mask: Int, code: Int, state: Int, changed: Int) {
        if ((changed and mask) != 0) onTrigger(code, (state and mask) != 0)
    }

    fun onScroll(v: Float) {
        if (v == 0f) return
        val code = if (v > 0f) Trigger.WHEEL_UP else Trigger.WHEEL_DOWN
        onTrigger(code, true)
        handler.postDelayed({ onTrigger(code, false) }, 40)
    }

    /** Solta tudo (ao liberar o mouse ou parar). */
    fun releaseAll() {
        handler.removeCallbacksAndMessages(null)
        repeating.clear()
        pressed.clear()
        lastButtons = 0
        engine.releaseAll()
    }
}
