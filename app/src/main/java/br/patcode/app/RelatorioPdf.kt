package br.patcode.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/** Gera o relatório em PDF (A4) usando o gerador nativo do Android. */
object RelatorioPdf {

    private const val LARG = 595   // A4 em pontos
    private const val ALT = 842
    private const val MARGEM = 36f
    private const val ALT_LINHA = 16f

    private val DOURADO = Color.rgb(0xD4, 0xAF, 0x37)
    private val CINZA = Color.rgb(0xF3, 0xF3, 0xF3)
    private val VERDE = Color.rgb(0x2E, 0x7D, 0x32)
    private val LARANJA = Color.rgb(0xE6, 0x51, 0x00)
    private val VERMELHO = Color.rgb(0xC6, 0x28, 0x28)

    private class Coluna(val titulo: String, val largura: Float)

    private class Escritor(val doc: PdfDocument, val rodape: String) {
        var numero = 0
        var pagina: PdfDocument.Page? = null
        lateinit var canvas: Canvas
        var y = MARGEM

        val normal = Paint().apply { color = Color.BLACK; textSize = 9f; isAntiAlias = true }
        val negrito = Paint().apply {
            color = Color.BLACK; textSize = 9f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titulo = Paint().apply {
            color = Color.BLACK; textSize = 18f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitulo = Paint().apply {
            color = Color.BLACK; textSize = 12f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pequeno = Paint().apply { color = Color.DKGRAY; textSize = 8f; isAntiAlias = true }
        val fundo = Paint().apply { style = Paint.Style.FILL }

        fun novaPagina() {
            pagina?.let { doc.finishPage(it) }
            numero++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(LARG, ALT, numero).create())
            pagina = p
            canvas = p.canvas
            y = MARGEM
            canvas.drawText("$rodape  –  página $numero", MARGEM, ALT - 18f, pequeno)
        }

        fun garantir(espaco: Float) {
            if (pagina == null || y + espaco > ALT - 40f) novaPagina()
        }

        fun finalizar() {
            pagina?.let { doc.finishPage(it) }
            pagina = null
        }
    }

    private fun cortar(texto: String, p: Paint, largura: Float): String {
        if (p.measureText(texto) <= largura) return texto
        var t = texto
        while (t.isNotEmpty() && p.measureText("$t…") > largura) t = t.dropLast(1)
        return "$t…"
    }

    private fun tabela(e: Escritor, colunas: List<Coluna>, linhas: List<List<String>>, cores: List<Int?>, colCor: Int) {
        fun cabecalho() {
            e.garantir(ALT_LINHA * 2)
            e.fundo.color = DOURADO
            e.canvas.drawRect(MARGEM, e.y, LARG - MARGEM, e.y + ALT_LINHA, e.fundo)
            var x = MARGEM + 3f
            for (c in colunas) {
                e.canvas.drawText(cortar(c.titulo, e.negrito, c.largura - 6f), x, e.y + 11.5f, e.negrito)
                x += c.largura
            }
            e.y += ALT_LINHA
        }
        cabecalho()
        linhas.forEachIndexed { i, l ->
            if (e.y + ALT_LINHA > ALT - 40f) { e.novaPagina(); cabecalho() }
            if (i % 2 == 1) {
                e.fundo.color = CINZA
                e.canvas.drawRect(MARGEM, e.y, LARG - MARGEM, e.y + ALT_LINHA, e.fundo)
            }
            var x = MARGEM + 3f
            colunas.forEachIndexed { ci, c ->
                val cor = if (ci == colCor) cores.getOrNull(i) else null
                val p = if (cor != null) Paint(e.negrito).apply { color = cor } else e.normal
                e.canvas.drawText(cortar(l.getOrElse(ci) { "" }, p, c.largura - 6f), x, e.y + 11.5f, p)
                x += c.largura
            }
            e.y += ALT_LINHA
        }
        if (linhas.isEmpty()) {
            e.canvas.drawText("(nenhum item)", MARGEM + 3f, e.y + 12f, e.pequeno)
            e.y += ALT_LINHA
        }
        e.y += 14f
    }

    fun gerar(
        nome: String,
        comp: Comparacao,
        geradoEm: String,
        saida: OutputStream,
        local: String = "",
        ord: Ordenacao = Ordenacao()
    ) {
        val doc = PdfDocument()
        val e = Escritor(doc, "PatCode – $nome")
        try {
            e.novaPagina()
            // Faixa dourada do título, com o Local / Setor logo abaixo
            val alturaFaixa = if (local.isNotBlank()) 54f else 34f
            e.fundo.color = DOURADO
            e.canvas.drawRect(MARGEM, e.y, LARG - MARGEM, e.y + alturaFaixa, e.fundo)
            e.canvas.drawText("Levantamento de Patrimônio", MARGEM + 10f, e.y + 23f, e.titulo)
            if (local.isNotBlank()) {
                e.canvas.drawText(
                    cortar("Local / Setor: $local", e.subtitulo, LARG - 2 * MARGEM - 20f),
                    MARGEM + 10f, e.y + 43f, e.subtitulo
                )
            }
            e.y += alturaFaixa + 16f
            e.canvas.drawText(cortar(nome, e.subtitulo, LARG - 2 * MARGEM), MARGEM, e.y, e.subtitulo)
            e.y += 16f
            e.canvas.drawText("Gerado em $geradoEm", MARGEM, e.y, e.normal)
            e.y += 13f
            e.canvas.drawText("Ordenado por: ${ord.descricao()}", MARGEM, e.y, e.normal)
            e.y += 20f

            val resumo = ArrayList<Pair<String, String>>()
            resumo.add("Itens lidos" to comp.totalLidos.toString())
            if (comp.temLista) {
                resumo.add("Itens na lista oficial" to comp.totalOficial.toString())
                resumo.add("Encontrados" to "${comp.encontrados}  (${comp.percentual()}%)")
                resumo.add("Faltando" to comp.faltando.size.toString())
                resumo.add("Não cadastrados" to comp.naoCadastrados.toString())
            }
            for ((k, v) in resumo) {
                e.canvas.drawText(k, MARGEM, e.y, e.negrito)
                e.canvas.drawText(v, MARGEM + 140f, e.y, e.normal)
                e.y += 14f
            }
            e.y += 14f

            // Itens lidos
            e.garantir(60f)
            e.canvas.drawText("Itens lidos", MARGEM, e.y, e.subtitulo)
            e.y += 8f
            val colLidos = listOf(
                Coluna("Nº", 22f), Coluna("Código", 70f), Coluna("Descrição", 125f),
                Coluna("Divisão/Seção", 82f), Coluna("Local", 70f), Coluna("Situação", 66f), Coluna("Data/hora", 88f)
            )
            val lidas = Ordenador.ordenar(comp.linhasLidas.asReversed(), ord)
            tabela(
                e, colLidos,
                lidas.mapIndexed { i, l ->
                    listOf((i + 1).toString(), l.codigo, l.descricao.ifBlank { l.observacao }, l.localOficial, l.local,
                        l.situacao.rotulo, l.dataHora.take(16))
                },
                lidas.map {
                    when (it.situacao) {
                        Situacao.ENCONTRADO -> VERDE
                        Situacao.NAO_CADASTRADO -> LARANJA
                        else -> null
                    }
                },
                colCor = 5
            )

            if (comp.temLista) {
                val faltando = Ordenador.ordenar(comp.faltando, ord)
                e.garantir(60f)
                e.canvas.drawText("Faltando (na lista oficial e não lidos)", MARGEM, e.y, e.subtitulo)
                e.y += 8f
                val colFalt = listOf(
                    Coluna("Nº", 26f), Coluna("Código", 84f), Coluna("Descrição", 220f),
                    Coluna("Divisão/Seção", 120f), Coluna("Situação", 73f)
                )
                tabela(
                    e, colFalt,
                    faltando.mapIndexed { i, l ->
                        listOf((i + 1).toString(), l.codigo, l.descricao, l.local, "Faltando")
                    },
                    faltando.map { VERMELHO },
                    colCor = 4
                )
            }
            e.finalizar()
            doc.writeTo(saida)
        } finally {
            doc.close()
        }
    }
}
