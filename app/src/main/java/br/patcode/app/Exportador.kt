package br.patcode.app

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Gera os arquivos de relatório: CSV, Excel (.xlsx) e texto para mensagem. */
object Exportador {

    // ---------------- CSV ----------------

    fun csv(comp: Comparacao): String {
        val linhas = (comp.linhasLidas + comp.faltando).map {
            val local = if (it.situacao == Situacao.FALTANDO) "" else it.local     // local digitado na leitura
            listOf(it.codigo, it.descricao, it.situacao.rotulo, it.localOficial, local, it.dataHora, it.formato, it.observacao)
        }
        return Csv.gerar(listOf("Codigo", "Descricao", "Situacao", "DivisaoSecao", "Local", "DataHora", "Formato", "Observacao"), linhas)
    }

    // ---------------- Texto (WhatsApp / e-mail) ----------------

    fun texto(nome: String, comp: Comparacao): String {
        val sb = StringBuilder()
        sb.append("*Levantamento de patrimônio*\n").append(nome).append("\n\n")
        sb.append("Itens lidos: ").append(comp.totalLidos).append('\n')
        if (comp.temLista) {
            sb.append("Lista oficial: ").append(comp.totalOficial).append('\n')
            sb.append("Encontrados: ").append(comp.encontrados).append(" (").append(comp.percentual()).append("%)\n")
            sb.append("Faltando: ").append(comp.faltando.size).append('\n')
            sb.append("Não cadastrados: ").append(comp.naoCadastrados).append('\n')
        }
        sb.append("\n*Itens lidos*\n")
        comp.linhasLidas.asReversed().forEachIndexed { n, l ->
            sb.append(n + 1).append(". ").append(l.codigo)
            if (l.descricao.isNotBlank()) sb.append(" – ").append(l.descricao)
            if (comp.temLista && l.situacao == Situacao.NAO_CADASTRADO) sb.append(" ⚠ não cadastrado")
            if (l.localOficial.isNotBlank()) sb.append(" | ").append(l.localOficial)
            if (l.local.isNotBlank()) sb.append(" | Local: ").append(l.local)
            if (l.observacao.isNotBlank()) sb.append(" | ").append(l.observacao)
            sb.append('\n')
        }
        if (comp.temLista && comp.faltando.isNotEmpty()) {
            sb.append("\n*Faltando*\n")
            comp.faltando.forEachIndexed { n, l ->
                sb.append(n + 1).append(". ").append(l.codigo)
                if (l.descricao.isNotBlank()) sb.append(" – ").append(l.descricao)
                if (l.local.isNotBlank()) sb.append(" | ").append(l.local)
                sb.append('\n')
            }
        }
        return sb.toString()
    }

    // ---------------- Excel (.xlsx) ----------------

    private class Aba(val nome: String, val larguras: List<Int>, val linhas: List<List<Any>>, val cabecalho: Boolean = true)

    fun xlsx(nome: String, comp: Comparacao, geradoEm: String): ByteArray {
        val abas = ArrayList<Aba>()

        val resumo = ArrayList<List<Any>>()
        resumo.add(listOf("Levantamento de patrimônio", ""))
        resumo.add(listOf("Levantamento", nome))
        resumo.add(listOf("Gerado em", geradoEm))
        resumo.add(listOf("Itens lidos", comp.totalLidos))
        if (comp.temLista) {
            resumo.add(listOf("Itens na lista oficial", comp.totalOficial))
            resumo.add(listOf("Encontrados", comp.encontrados))
            resumo.add(listOf("Faltando", comp.faltando.size))
            resumo.add(listOf("Não cadastrados", comp.naoCadastrados))
            resumo.add(listOf("% encontrado", "${comp.percentual()}%"))
        }
        abas.add(Aba("Resumo", listOf(28, 45), resumo))

        val cabLidos = listOf("Nº", "Código", "Descrição", "Situação", "Divisão/Seção", "Local", "Data/Hora", "Formato", "Observação")
        val lidos = ArrayList<List<Any>>()
        lidos.add(cabLidos)
        comp.linhasLidas.asReversed().forEachIndexed { i, l ->
            lidos.add(listOf(i + 1, l.codigo, l.descricao, l.situacao.rotulo, l.localOficial, l.local, l.dataHora, l.formato, l.observacao))
        }
        abas.add(Aba("Lidos", listOf(6, 18, 40, 16, 22, 18, 20, 14, 30), lidos))

        if (comp.temLista) {
            val falt = ArrayList<List<Any>>()
            falt.add(listOf("Nº", "Código", "Descrição", "Divisão/Seção (lista oficial)"))
            comp.faltando.forEachIndexed { i, l -> falt.add(listOf(i + 1, l.codigo, l.descricao, l.local)) }
            abas.add(Aba("Faltando", listOf(6, 18, 45, 28), falt))

            val nc = ArrayList<List<Any>>()
            nc.add(listOf("Nº", "Código", "Local", "Data/Hora", "Observação"))
            comp.linhasLidas.asReversed().filter { it.situacao == Situacao.NAO_CADASTRADO }
                .forEachIndexed { i, l -> nc.add(listOf(i + 1, l.codigo, l.local, l.dataHora, l.observacao)) }
            abas.add(Aba("Não cadastrados", listOf(6, 18, 24, 20, 30), nc))
        }
        return montarXlsx(abas)
    }

    private fun xml(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch < ' ' && ch != '\t' && ch != '\n' && ch != '\r' -> {}
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun montarXlsx(abas: List<Aba>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(nome: String, conteudo: String) {
                z.putNextEntry(ZipEntry(nome))
                z.write(conteudo.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            val hdr = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

            put("[Content_Types].xml", hdr +
                    "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                    "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                    abas.indices.joinToString("") {
                        "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    } + "</Types>")

            put("_rels/.rels", hdr +
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                    "</Relationships>")

            put("xl/workbook.xml", hdr +
                    "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                    "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
                    abas.mapIndexed { i, a -> "<sheet name=\"${xml(a.nome)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
                    "</sheets></workbook>")

            put("xl/_rels/workbook.xml.rels", hdr +
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    abas.indices.joinToString("") {
                        "<Relationship Id=\"rId${it + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>"
                    } +
                    "<Relationship Id=\"rId${abas.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
                    "</Relationships>")

            // Estilos: 0 = normal, 1 = cabeçalho (negrito, fundo dourado), 2 = negrito
            put("xl/styles.xml", hdr +
                    "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                    "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
                    "<font><b/><sz val=\"11\"/><color rgb=\"FF000000\"/><name val=\"Calibri\"/></font></fonts>" +
                    "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill>" +
                    "<fill><patternFill patternType=\"gray125\"/></fill>" +
                    "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFD4AF37\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>" +
                    "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
                    "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                    "<cellXfs count=\"3\">" +
                    "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
                    "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/>" +
                    "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
                    "</cellXfs>" +
                    "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>" +
                    "</styleSheet>")

            abas.forEachIndexed { i, aba -> put("xl/worksheets/sheet${i + 1}.xml", hdr + montarAba(aba)) }
        }
        return out.toByteArray()
    }

    private fun montarAba(aba: Aba): String {
        val sb = StringBuilder()
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        if (aba.cabecalho && aba.nome != "Resumo") {
            sb.append("<sheetViews><sheetView workbookViewId=\"0\">")
                .append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                .append("</sheetView></sheetViews>")
        }
        sb.append("<cols>")
        aba.larguras.forEachIndexed { i, w ->
            sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>")
        }
        sb.append("</cols><sheetData>")
        aba.linhas.forEachIndexed { r, linha ->
            val nr = r + 1
            val estilo = when {
                aba.nome == "Resumo" && r == 0 -> 1
                aba.nome == "Resumo" -> 0
                r == 0 -> 1
                else -> 0
            }
            sb.append("<row r=\"$nr\">")
            linha.forEachIndexed { c, v ->
                val ref = ImportadorLista.letraColuna(c) + nr
                val s = if (aba.nome == "Resumo" && c == 0 && r > 0) 2 else estilo
                val attrS = if (s != 0) " s=\"$s\"" else ""
                if (v is Number) {
                    sb.append("<c r=\"$ref\"$attrS><v>$v</v></c>")
                } else {
                    val t = v.toString()
                    if (t.isEmpty() && s == 0) return@forEachIndexed
                    sb.append("<c r=\"$ref\" t=\"inlineStr\"$attrS><is><t xml:space=\"preserve\">")
                        .append(xml(t)).append("</t></is></c>")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }
}
