package br.patcode.app

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

/** Lista de itens (lidos ou faltando) da tela principal. */
class ItensAdapter(
    private val linhas: List<Linha>,
    private val aoClicar: (Linha) -> Unit
) : RecyclerView.Adapter<ItensAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val codigo: TextView = v.findViewById(R.id.txtCodigo)
        val situacao: TextView = v.findViewById(R.id.txtSituacao)
        val descricao: TextView = v.findViewById(R.id.txtDescricao)
        val detalhes: TextView = v.findViewById(R.id.txtDetalhes)
        val obs: TextView = v.findViewById(R.id.txtObs)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_patrimonio, parent, false))

    override fun getItemCount() = linhas.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val l = linhas[pos]
        val ctx = h.itemView.context
        h.codigo.text = l.codigo

        val cor = when (l.situacao) {
            Situacao.ENCONTRADO -> R.color.verde
            Situacao.NAO_CADASTRADO -> R.color.laranja
            Situacao.FALTANDO -> R.color.vermelho
            Situacao.LIDO -> 0
        }
        if (cor == 0) {
            h.situacao.visibility = View.GONE
        } else {
            h.situacao.visibility = View.VISIBLE
            h.situacao.text = l.situacao.rotulo.uppercase()
            h.situacao.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, cor))
        }

        h.descricao.text = l.descricao
        h.descricao.visibility = if (l.descricao.isBlank()) View.GONE else View.VISIBLE

        val det = if (l.situacao == Situacao.FALTANDO)
            listOf(if (l.local.isNotBlank()) "Local oficial: ${l.local}" else "", "toque para marcar como encontrado")
        else
            listOf(l.dataHora, l.localOficial.ifBlank { l.local }, l.formato)   // local da lista: Divisão/Seção
        h.detalhes.text = det.filter { it.isNotBlank() }.joinToString("  ·  ")

        h.obs.text = l.observacao
        h.obs.visibility = if (l.observacao.isBlank()) View.GONE else View.VISIBLE
        h.itemView.setOnClickListener { aoClicar(l) }
    }
}
