package com.mapeador.app

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Guarda erros num arquivo para o app mostrar na tela inicial. */
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "crash.txt")

    fun write(ctx: Context, tag: String, t: Throwable) {
        try {
            val f = file(ctx)
            if (f.exists() && f.length() > 30000) f.delete()
            val time = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date())
            f.appendText("$time [$tag]\n${Log.getStackTraceString(t)}\n\n")
        } catch (e: Exception) {
        }
    }

    fun read(ctx: Context): String {
        return try {
            val f = file(ctx)
            if (f.exists()) f.readText() else ""
        } catch (e: Exception) {
            ""
        }
    }

    fun clear(ctx: Context) {
        try {
            file(ctx).delete()
        } catch (e: Exception) {
        }
    }
}
