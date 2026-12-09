package com.mapeador.app

import android.content.Context
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Códigos de gatilho: teclas usam o keyCode do Android; mouse usa números negativos. */
object Trigger {
    const val NONE = 0
    const val MOUSE_LEFT = -1
    const val MOUSE_RIGHT = -2
    const val MOUSE_MIDDLE = -3
    const val MOUSE_BACK = -4
    const val MOUSE_FORWARD = -5
    const val WHEEL_UP = -6
    const val WHEEL_DOWN = -7

    fun label(code: Int): String = when (code) {
        NONE -> "?"
        MOUSE_LEFT -> "M1"
        MOUSE_RIGHT -> "M2"
        MOUSE_MIDDLE -> "M3"
        MOUSE_BACK -> "M4"
        MOUSE_FORWARD -> "M5"
        WHEEL_UP -> "Roda↑"
        WHEEL_DOWN -> "Roda↓"
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").take(7)
    }
}

enum class Behavior(val label: String) {
    HOLD("Segurar"),
    TAP("Toque"),
    REPEAT("Repetir")
}

/** Botão na tela. x e y são frações (0..1) da largura e altura da tela. */
class KeyButton(
    val id: Int,
    var trigger: Int = Trigger.NONE,
    var behavior: Behavior = Behavior.HOLD,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    var size: Int = 6
)

/** Joystick virtual controlado por W A S D. */
class Stick(var x: Float = 0.17f, var y: Float = 0.70f, var size: Int = 8) {
    var up = KeyEvent.KEYCODE_W
    var down = KeyEvent.KEYCODE_S
    var left = KeyEvent.KEYCODE_A
    var right = KeyEvent.KEYCODE_D
}

/** Área de giro da câmera (mouse). */
class Aim(var x: Float = 0.75f, var y: Float = 0.45f, var size: Int = 10)

class Profile {
    var sensX = 2.0f
    var sensY = 1.0f
    var fireSensEnabled = false
    var sensFireX = 3.0f
    var frameHz = 60
    var nextId = 1
    var stick = Stick()
    var aim = Aim()
    val buttons = mutableListOf<KeyButton>()
}

object Geo {
    fun btnR(size: Int, minDim: Int) = size * 0.0075f * minDim
    fun stickR(size: Int, minDim: Int) = size * 0.012f * minDim
    fun aimR(size: Int, minDim: Int) = size * 0.02f * minDim
}

object ProfileStore {
    private const val FILE = "profile.json"

    fun defaultProfile(): Profile {
        val p = Profile()
        fun add(t: Int, b: Behavior, x: Float, y: Float, s: Int) {
            p.buttons.add(KeyButton(p.nextId++, t, b, x, y, s))
        }
        add(Trigger.MOUSE_LEFT, Behavior.HOLD, 0.88f, 0.70f, 9)
        add(KeyEvent.KEYCODE_SPACE, Behavior.TAP, 0.93f, 0.55f, 6)
        add(KeyEvent.KEYCODE_R, Behavior.TAP, 0.80f, 0.88f, 6)
        return p
    }

    fun load(ctx: Context): Profile {
        val f = File(ctx.filesDir, FILE)
        if (!f.exists()) return defaultProfile()
        return try {
            fromJson(JSONObject(f.readText()))
        } catch (e: Exception) {
            defaultProfile()
        }
    }

    fun save(ctx: Context, p: Profile) {
        File(ctx.filesDir, FILE).writeText(toJson(p).toString())
    }

    fun backup(ctx: Context, p: Profile): File? {
        val dir = ctx.getExternalFilesDir(null) ?: return null
        val f = File(dir, "backup.json")
        f.writeText(toJson(p).toString(2))
        return f
    }

    fun restore(ctx: Context): Profile? {
        val dir = ctx.getExternalFilesDir(null) ?: return null
        val f = File(dir, "backup.json")
        if (!f.exists()) return null
        return try {
            fromJson(JSONObject(f.readText()))
        } catch (e: Exception) {
            null
        }
    }

    private fun toJson(p: Profile): JSONObject {
        val o = JSONObject()
        o.put("sensX", p.sensX.toDouble())
        o.put("sensY", p.sensY.toDouble())
        o.put("fireSensEnabled", p.fireSensEnabled)
        o.put("sensFireX", p.sensFireX.toDouble())
        o.put("frameHz", p.frameHz)
        o.put("nextId", p.nextId)
        val s = JSONObject()
        s.put("x", p.stick.x.toDouble())
        s.put("y", p.stick.y.toDouble())
        s.put("size", p.stick.size)
        o.put("stick", s)
        val a = JSONObject()
        a.put("x", p.aim.x.toDouble())
        a.put("y", p.aim.y.toDouble())
        a.put("size", p.aim.size)
        o.put("aim", a)
        val arr = JSONArray()
        for (b in p.buttons) {
            val j = JSONObject()
            j.put("id", b.id)
            j.put("trigger", b.trigger)
            j.put("behavior", b.behavior.name)
            j.put("x", b.x.toDouble())
            j.put("y", b.y.toDouble())
            j.put("size", b.size)
            arr.put(j)
        }
        o.put("buttons", arr)
        return o
    }

    private fun fromJson(o: JSONObject): Profile {
        val p = Profile()
        p.sensX = o.optDouble("sensX", 2.0).toFloat()
        p.sensY = o.optDouble("sensY", 1.0).toFloat()
        p.fireSensEnabled = o.optBoolean("fireSensEnabled", false)
        p.sensFireX = o.optDouble("sensFireX", 3.0).toFloat()
        p.frameHz = o.optInt("frameHz", 60)
        p.nextId = o.optInt("nextId", 1)
        o.optJSONObject("stick")?.let {
            p.stick.x = it.optDouble("x", 0.17).toFloat()
            p.stick.y = it.optDouble("y", 0.70).toFloat()
            p.stick.size = it.optInt("size", 8)
        }
        o.optJSONObject("aim")?.let {
            p.aim.x = it.optDouble("x", 0.75).toFloat()
            p.aim.y = it.optDouble("y", 0.45).toFloat()
            p.aim.size = it.optInt("size", 10)
        }
        val arr = o.optJSONArray("buttons")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val j = arr.getJSONObject(i)
                val bh = try {
                    Behavior.valueOf(j.optString("behavior", "HOLD"))
                } catch (e: Exception) {
                    Behavior.HOLD
                }
                p.buttons.add(
                    KeyButton(
                        j.getInt("id"),
                        j.optInt("trigger", Trigger.NONE),
                        bh,
                        j.optDouble("x", 0.5).toFloat(),
                        j.optDouble("y", 0.5).toFloat(),
                        j.optInt("size", 6)
                    )
                )
            }
        }
        return p
    }
}
