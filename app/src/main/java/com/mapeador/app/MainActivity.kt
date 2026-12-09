package com.mapeador.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var status: TextView? = null
    private var errBox: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            buildUi()
        } catch (e: Exception) {
            val tv = TextView(this)
            tv.text = Log.getStackTraceString(e)
            tv.setTextIsSelectable(true)
            val sv = ScrollView(this)
            sv.addView(tv)
            setContentView(sv)
        }
    }

    private fun buildUi() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(pad, pad, pad, pad)

        val title = TextView(this)
        title.text = "Mapeador v0.2"
        title.textSize = 26f
        root.addView(title)

        val st = TextView(this)
        st.textSize = 16f
        st.setPadding(0, pad / 2, 0, pad / 2)
        root.addView(st)
        status = st

        val help = TextView(this)
        help.text = "Como usar:\n" +
            "1. Toque em \"Liberar configurações restritas\" e, no menu ⋮ do app, escolha \"Permitir configurações restritas\" (Android 13+).\n" +
            "2. Toque em \"Abrir Acessibilidade\" e ative o serviço Mapeador.\n" +
            "3. Aparece uma bolinha vermelha. Toque nela: Editar (monta o layout) e Jogar.\n" +
            "4. Jogando: F1 solta ou prende o mouse."
        help.setPadding(0, 0, 0, pad / 2)
        root.addView(help)

        root.addView(button("Liberar configurações restritas") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        root.addView(button("Abrir Acessibilidade") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("Mostrar bolinha flutuante") {
            TouchService.instance?.showBubble()
            refresh()
        })

        val errTitle = TextView(this)
        errTitle.text = "Último erro (mande para o Claude):"
        errTitle.setPadding(0, pad, 0, 0)
        root.addView(errTitle)

        val eb = TextView(this)
        eb.textSize = 11f
        eb.setTextIsSelectable(true)
        root.addView(eb)
        errBox = eb

        root.addView(button("Copiar erro") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("erro", CrashLog.read(this)))
            Toast.makeText(this, "Erro copiado", Toast.LENGTH_SHORT).show()
        })
        root.addView(button("Limpar erro") {
            CrashLog.clear(this)
            refresh()
        })

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun button(label: String, onClick: () -> Unit): View {
        val b = Button(this)
        b.text = label
        b.setOnClickListener { onClick() }
        return b
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        status?.text = if (TouchService.instance != null) "Serviço: ATIVO ✅" else "Serviço: desligado ❌"
        val log = CrashLog.read(this)
        errBox?.text = if (log.isEmpty()) "(nenhum)" else log
    }
}
