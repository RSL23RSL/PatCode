package br.patcode.app

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Tela para criar, abrir, renomear e excluir levantamentos. */
class LevantamentosActivity : AppCompatActivity() {

    private lateinit var repo: Repositorio
    private val levs = mutableListOf<Levantamento>()
    private lateinit var adapter: Adapter
    private var atual: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_levantamentos)
        title = "Levantamentos"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        repo = Repositorio(getExternalFilesDir(null) ?: filesDir)
        atual = intent.getStringExtra(EXTRA_ATUAL) ?: ""

        adapter = Adapter()
        findViewById<RecyclerView>(R.id.listaLevantamentos).apply {
            layoutManager = LinearLayoutManager(this@LevantamentosActivity)
            adapter = this@LevantamentosActivity.adapter
        }
        findViewById<View>(R.id.btnNovo).setOnClickListener { novo() }
        recarregar()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun recarregar() {
        levs.clear()
        levs.addAll(repo.listar())
        adapter.notifyDataSetChanged()
    }

    private fun campo(texto: String, dica: String) = EditText(this).apply {
        setText(texto)
        hint = dica
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setSelection(text.length)
    }

    private fun comMargem(v: View): View = FrameLayout(this).apply {
        val m = (20 * resources.displayMetrics.density).toInt()
        setPadding(m, m / 2, m, 0)
        addView(v)
    }

    private fun novo() {
        val c = campo("", "Ex.: Prédio A – 2026")
        MaterialAlertDialogBuilder(this)
            .setTitle("Novo levantamento")
            .setView(comMargem(c))
            .setPositiveButton("Criar") { _, _ ->
                val lv = repo.criar(c.text.toString())
                abrir(lv, novo = true)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun abrir(lv: Levantamento, novo: Boolean = false) {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_ID, lv.id).putExtra(EXTRA_NOVO, novo))
        finish()
    }

    private fun opcoes(lv: Levantamento) {
        MaterialAlertDialogBuilder(this)
            .setTitle(lv.nome)
            .setItems(arrayOf("Abrir", "Renomear", "Excluir")) { _, i ->
                when (i) {
                    0 -> abrir(lv)
                    1 -> renomear(lv)
                    2 -> excluir(lv)
                }
            }
            .show()
    }

    private fun renomear(lv: Levantamento) {
        val c = campo(lv.nome, "Nome do levantamento")
        MaterialAlertDialogBuilder(this)
            .setTitle("Renomear")
            .setView(comMargem(c))
            .setPositiveButton("Salvar") { _, _ -> repo.renomear(lv, c.text.toString()); recarregar() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun excluir(lv: Levantamento) {
        val n = repo.carregarLeituras(lv.id).size
        MaterialAlertDialogBuilder(this)
            .setTitle("Excluir \"${lv.nome}\"?")
            .setMessage("As $n leituras e a lista oficial deste levantamento serão apagadas do celular. " +
                    "Isso não pode ser desfeito. Compartilhe o relatório antes, se precisar dele.")
            .setPositiveButton("Excluir") { _, _ ->
                repo.excluir(lv)
                Toast.makeText(this, "Levantamento excluído", Toast.LENGTH_SHORT).show()
                recarregar()
                if (lv.id == atual) setResult(RESULT_OK, Intent().putExtra(EXTRA_ID, ""))
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private inner class Adapter : RecyclerView.Adapter<Adapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val nome: TextView = v.findViewById(R.id.txtNome)
            val info: TextView = v.findViewById(R.id.txtInfo)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_levantamento, parent, false))

        override fun getItemCount() = levs.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val lv = levs[pos]
            h.nome.text = if (lv.id == atual) "★ ${lv.nome}  (atual)" else lv.nome
            val lidos = repo.carregarLeituras(lv.id).size
            val oficial = repo.carregarLista(lv.id).size
            h.info.text = buildString {
                append("Criado em ").append(lv.criadoEm.take(10))
                append("  ·  ").append(lidos).append(if (lidos == 1) " leitura" else " leituras")
                if (oficial > 0) append("  ·  lista oficial: ").append(oficial).append(" itens")
            }
            h.itemView.setOnClickListener { abrir(lv) }
            h.itemView.setOnLongClickListener { opcoes(lv); true }
        }
    }

    companion object {
        const val EXTRA_ATUAL = "atual"
        const val EXTRA_ID = "id"
        const val EXTRA_NOVO = "novo"
    }
}
