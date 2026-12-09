package com.mapeador.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class TouchService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: TouchService? = null
        const val TOGGLE_KEY = KeyEvent.KEYCODE_F1
    }

    private var engineOrNull: TouchEngine? = null
    val engine: TouchEngine
        get() = engineOrNull ?: TouchEngine(this).also { engineOrNull = it }

    var profile: Profile = Profile()
    private var wmOrNull: WindowManager? = null
    private val main = Handler(Looper.getMainLooper())

    private var bubble: Bubble? = null
    private var playView: PlayView? = null
    private var editor: EditorView? = null
    private var controller: PlayController? = null
    private var captureOn = false

    var playing = false
        private set

    private val wm: WindowManager
        get() = wmOrNull ?: (getSystemService(WINDOW_SERVICE) as WindowManager).also { wmOrNull = it }

    private fun report(tag: String, e: Throwable) {
        CrashLog.write(this, tag, e)
        toast("Erro em $tag. Abra o app Mapeador e copie o erro.")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        try {
            profile = ProfileStore.load(this)
        } catch (e: Exception) {
            profile = ProfileStore.defaultProfile()
            CrashLog.write(this, "perfil", e)
        }
        showBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        try {
            stopPlay()
            closeEditor()
            hideBubble()
            engineOrNull?.destroy()
        } catch (e: Exception) {
            CrashLog.write(this, "unbind", e)
        }
        instance = null
        return super.onUnbind(intent)
    }

    // ---------- teclado ----------

    override fun onKeyEvent(event: KeyEvent): Boolean {
        return try {
            handleKey(event)
        } catch (e: Exception) {
            CrashLog.write(this, "tecla", e)
            false
        }
    }

    private fun handleKey(event: KeyEvent): Boolean {
        val ed = editor
        if (ed != null && ed.awaitingKey) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) ed.onKeyPicked(event.keyCode)
            return true
        }
        if (!playing) return false
        if (event.keyCode == TOGGLE_KEY) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) setCapture(!captureOn)
            return true
        }
        if (!captureOn) return false
        return controller?.onTrigger(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount) ?: false
    }

    // ---------- janelas ----------

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        val dm = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(dm)
        return Pair(dm.widthPixels, dm.heightPixels)
    }

    private fun params(touchable: Boolean, focusable: Boolean, w: Int, h: Int): WindowManager.LayoutParams {
        var f = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) f = f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (!focusable) f = f or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val lp = WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, f, PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        return lp
    }

    fun toast(msg: String) {
        try {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
        }
    }

    // ---------- bolha flutuante ----------

    fun showBubble() {
        if (bubble != null) return
        try {
            val b = Bubble(this, wm)
            b.show()
            bubble = b
        } catch (e: Exception) {
            bubble = null
            report("bolinha", e)
        }
    }

    fun hideBubble() {
        bubble?.remove()
        bubble = null
    }

    // ---------- editor ----------

    fun openEditor() {
        try {
            if (playing) stopPlay()
            if (editor != null) return
            val (w, h) = screenSize()
            val ed = EditorView(this, profile, w, h)
            wm.addView(ed, params(touchable = true, focusable = false, w = w, h = h))
            editor = ed
        } catch (e: Exception) {
            editor = null
            report("editor", e)
        }
    }

    fun closeEditor() {
        val ed = editor ?: return
        try {
            wm.removeView(ed)
        } catch (e: Exception) {
        }
        editor = null
    }

    fun restoreBackup() {
        val p = ProfileStore.restore(this)
        if (p == null) {
            toast("Nenhum backup encontrado")
            return
        }
        profile = p
        ProfileStore.save(this, p)
        closeEditor()
        openEditor()
        toast("Backup restaurado")
    }

    // ---------- jogar ----------

    fun startPlay() {
        if (playing) return
        try {
            closeEditor()
            val (w, h) = screenSize()
            val eng = engine
            eng.maxX = w.toFloat()
            eng.maxY = h.toFloat()
            eng.frameMs = (1000L / profile.frameHz.coerceAtLeast(10)).coerceAtLeast(8L)
            val c = PlayController(eng, profile, w, h)
            controller = c
            val v = PlayView(this, c) { onCaptureLost() }
            wm.addView(v, params(touchable = false, focusable = true, w = w, h = h))
            playView = v
            playing = true
            setCapture(true)
            bubble?.refresh()
            toast("Jogando. F1 solta/prende o mouse")
        } catch (e: Exception) {
            report("jogar", e)
            val v = playView
            if (v != null) {
                try {
                    wm.removeView(v)
                } catch (x: Exception) {
                }
            }
            playView = null
            controller = null
            playing = false
            captureOn = false
            bubble?.refresh()
        }
    }

    fun stopPlay() {
        if (!playing) return
        try {
            controller?.releaseAll()
        } catch (e: Exception) {
            CrashLog.write(this, "parar", e)
        }
        controller = null
        val v = playView
        if (v != null) {
            try {
                v.setCapture(false)
            } catch (e: Exception) {
            }
            try {
                wm.removeView(v)
            } catch (e: Exception) {
            }
        }
        playView = null
        playing = false
        captureOn = false
        bubble?.refresh()
    }

    private fun onCaptureLost() {
        main.post { if (captureOn) setCapture(false) }
    }

    private fun setCapture(on: Boolean) {
        val v = playView ?: return
        captureOn = on
        try {
            val lp = v.layoutParams as WindowManager.LayoutParams
            lp.flags = if (on) {
                lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            } else {
                lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            }
            wm.updateViewLayout(v, lp)
            v.setCapture(on)
        } catch (e: Exception) {
            report("mouse", e)
        }
        if (!on) controller?.releaseAll()
    }
}
