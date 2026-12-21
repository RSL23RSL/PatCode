package br.patcode.app

import java.text.Collator
import java.util.Locale

/** Colunas pelas quais o relatório PDF pode ser ordenado. */
enum class CampoOrdem(val rotulo: String) {
    LEITURA("Ordem de leitura"),
    CODIGO("Código"),
    DESCRICAO("Descrição"),
    LOCAL("Local / Setor"),
    SITUACAO("Situação"),
    DATA("Data/hora"),
    DIVISAO_SECAO("Divisão/Seção")      // no fim: a escolha salva nas preferências continua valendo
}

/** 1º critério (crescente ou decrescente) e um 2º critério opcional (sempre crescente). */
data class Ordenacao(
    val campo1: CampoOrdem = CampoOrdem.LEITURA,
    val decrescente: Boolean = false,
    val campo2: CampoOrdem? = null
) {
    fun descricao(): String {
        val s = StringBuilder(campo1.rotulo).append(if (decrescente) " (decrescente)" else " (crescente)")
        if (campo2 != null) s.append(", depois ").append(campo2.rotulo)
        return s.toString()
    }
}

object Ordenador {

    private val collator: Collator = Collator.getInstance(Locale("pt", "BR")).apply { strength = Collator.PRIMARY }
    private val reData = Regex("(\\d{2})/(\\d{2})/(\\d{4})(?:\\s+(\\d{2}):(\\d{2})(?::(\\d{2}))?)?")

    /** "03/12/2026 14:05:09" → "20261203140509" (ordenável). */
    fun chaveData(s: String): String {
        val m = reData.find(s) ?: return ""
        val g = m.groupValues
        return g[3] + g[2] + g[1] + g[4].ifEmpty { "00" } + g[5].ifEmpty { "00" } + g[6].ifEmpty { "00" }
    }

    /** Números comparados como números (2 antes de 10); textos em ordem alfabética. */
    fun compararCodigo(a: String, b: String): Int {
        val na = normalizarCodigo(a)
        val nb = normalizarCodigo(b)
        val numA = na.isNotEmpty() && na.all { it in '0'..'9' }
        val numB = nb.isNotEmpty() && nb.all { it in '0'..'9' }
        return when {
            numA && numB -> if (na.length != nb.length) na.length.compareTo(nb.length) else na.compareTo(nb)
            numA -> -1
            numB -> 1
            else -> collator.compare(na, nb)
        }
    }

    private fun valor(campo: CampoOrdem, l: Linha): String = when (campo) {
        CampoOrdem.LEITURA -> ""
        CampoOrdem.CODIGO -> l.codigo
        CampoOrdem.DESCRICAO -> l.descricao
        CampoOrdem.LOCAL -> l.local
        CampoOrdem.SITUACAO -> l.situacao.rotulo
        CampoOrdem.DATA -> chaveData(l.dataHora)
        CampoOrdem.DIVISAO_SECAO -> l.localOficial
    }

    /** Compara por um campo; valores vazios ficam sempre no fim, em qualquer sentido. */
    private fun comparar(campo: CampoOrdem, a: IndexedValue<Linha>, b: IndexedValue<Linha>, desc: Boolean): Int {
        if (campo == CampoOrdem.LEITURA) {
            val r = a.index.compareTo(b.index)
            return if (desc) -r else r
        }
        val va = valor(campo, a.value).trim()
        val vb = valor(campo, b.value).trim()
        if (va.isEmpty() && vb.isEmpty()) return 0
        if (va.isEmpty()) return 1
        if (vb.isEmpty()) return -1
        val r = when (campo) {
            CampoOrdem.CODIGO -> compararCodigo(va, vb)
            CampoOrdem.DATA -> va.compareTo(vb)
            else -> collator.compare(va, vb)
        }
        return if (desc) -r else r
    }

    /**
     * Ordena as linhas. A ordem recebida é a "ordem de leitura"
     * (cronológica para os lidos; ordem da lista para os faltando)
     * e serve de desempate final.
     */
    fun ordenar(linhas: List<Linha>, ord: Ordenacao): List<Linha> {
        val c2 = ord.campo2
        return linhas.withIndex().sortedWith { a, b ->
            var r = comparar(ord.campo1, a, b, ord.decrescente)
            if (r == 0 && c2 != null) r = comparar(c2, a, b, false)
            if (r == 0) r = a.index.compareTo(b.index)
            r
        }.map { it.value }
    }
}
