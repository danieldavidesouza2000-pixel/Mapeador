package com.mapeador.app

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import rikka.shizuku.Shizuku

/** Conexão com o Shizuku e com o InjectorService. */
object ShizukuLink {

    @Volatile
    var binder: IBinder? = null
        private set

    @Volatile
    var message: String = "Shizuku: não conectado"
        private set

    var onChange: (() -> Unit)? = null

    private var bound = false
    private var registered = false
    private var appCtx: Context? = null
    private var sendFailed = false

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder = service
            sendFailed = false
            message = "Shizuku: conectado ✅ (" + selfTest() + ")"
            onChange?.invoke()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
            bound = false
            message = "Shizuku: desconectado"
            onChange?.invoke()
        }
    }

    private val permListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        if (result == PackageManager.PERMISSION_GRANTED) {
            bind()
        } else {
            message = "Shizuku: permissão negada"
            onChange?.invoke()
        }
    }

    fun ready(): Boolean {
        val b = binder ?: return false
        return b.isBinderAlive
    }

    fun connect(ctx: Context) {
        appCtx = ctx.applicationContext
        try {
            if (!registered) {
                Shizuku.addRequestPermissionResultListener(permListener)
                registered = true
            }
            if (!Shizuku.pingBinder()) {
                message = "Shizuku: não está rodando. Abra o app Shizuku e inicie o serviço."
                onChange?.invoke()
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bind()
            } else {
                message = "Shizuku: aguardando permissão…"
                Shizuku.requestPermission(1001)
            }
        } catch (e: Throwable) {
            message = "Shizuku erro: $e"
            CrashLog.write(ctx, "shizuku", e)
        }
        onChange?.invoke()
    }

    private fun bind() {
        if (bound && ready()) return
        val ctx = appCtx ?: return
        try {
            val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, InjectorService::class.java.name))
                .processNameSuffix("injector")
                .debuggable(false)
                .daemon(false)
                .version(3)
            Shizuku.bindUserService(args, conn)
            bound = true
            message = "Shizuku: conectando…"
        } catch (e: Throwable) {
            message = "Shizuku erro ao conectar: $e"
            CrashLog.write(ctx, "shizuku-bind", e)
        }
        onChange?.invoke()
    }

    private fun selfTest(): String {
        val b = binder ?: return "sem serviço"
        val d = Parcel.obtain()
        val r = Parcel.obtain()
        return try {
            b.transact(2, d, r, 0)
            r.readString() ?: "sem resposta"
        } catch (e: Throwable) {
            "erro: $e"
        } finally {
            d.recycle()
            r.recycle()
        }
    }

    fun send(downTime: Long, action: Int, ids: IntArray, xs: FloatArray, ys: FloatArray) {
        val b = binder ?: return
        val d = Parcel.obtain()
        try {
            d.writeLong(downTime)
            d.writeInt(action)
            d.writeInt(ids.size)
            for (i in ids.indices) {
                d.writeInt(ids[i])
                d.writeFloat(xs[i])
                d.writeFloat(ys[i])
            }
            b.transact(1, d, null, IBinder.FLAG_ONEWAY)
        } catch (e: Throwable) {
            if (!sendFailed) {
                sendFailed = true
                appCtx?.let { CrashLog.write(it, "enviar-toque", e) }
            }
        } finally {
            d.recycle()
        }
    }
}
