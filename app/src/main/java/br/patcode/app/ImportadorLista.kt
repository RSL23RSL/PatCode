package br.patcode.app

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Lê a lista oficial de patrimônio a partir de um arquivo:
 *  - Excel (.xlsx) – usa a primeira aba da planilha
 *  - CSV / TXT     – separador ; , ou TAB (detectado automaticamente)
 * Devolve a tabela como lista de linhas (a primeira linha é o cabeçalho).
 */
object ImportadorLista {

    class FormatoNaoSuportado(msg: String) : Exception(msg)

    fun lerTabela(bytes: ByteArray): List<List<String>> {
        if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            return lerXlsx(bytes)
        }
        if (bytes.size >= 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()) {
            throw FormatoNaoSuportado(
                "Arquivo do Excel antigo (.xls). Abra no Excel e use \"Salvar como\" → " +
                        "\"Pasta de Trabalho do Excel (.xlsx)\" ou \"CSV\"."
            )
        }
        val texto = decodificar(bytes)
        val primeira = texto.removePrefix(Csv.BOM).lineSequence().firstOrNull { it.isNotBlank() } ?: ""
        val sep = listOf(';', ',', '\t').maxByOrNull { c -> primeira.count { it == c } } ?: ';'
        return limpar(Csv.ler(texto, sep))
    }

    /** UTF-8 quando válido; senão Windows-1252 (padrão do Excel em português). */
    private fun decodificar(bytes: ByteArray): String {
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
    }

    private fun limpar(tabela: List<List<String>>): List<List<String>> =
        tabela.map { l -> l.map { it.trim() } }.filter { l -> l.any { it.isNotEmpty() } }

    // ---------------- XLSX ----------------

    private fun lerXlsx(bytes: ByteArray): List<List<String>> {
        val partes = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val nome = e.name.trimStart('/')
                if (nome.startsWith("xl/") && nome.endsWith(".xml") || nome.endsWith(".rels")) {
                    partes[nome] = zip.readBytes()
                }
            }
        }
        val compartilhadas = partes["xl/sharedStrings.xml"]?.let { lerStrings(it) } ?: emptyList()
        val caminhoAba = primeiraAba(partes)
            ?: throw FormatoNaoSuportado("Não encontrei nenhuma aba na planilha.")
        val aba = partes[caminhoAba] ?: throw FormatoNaoSuportado("Aba da planilha não encontrada.")
        return limpar(lerAba(aba, compartilhadas))
    }

    private fun doc(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun filhos(e: Node, nome: String): List<Element> {
        val r = ArrayList<Element>()
        val l = e.childNodes
        for (i in 0 until l.length) {
            val n = l.item(i)
            if (n is Element && (n.localName ?: n.nodeName.substringAfter(':')) == nome) r.add(n)
        }
        return r
    }

    private fun todos(e: Node, nome: String): List<Element> {
        val r = ArrayList<Element>()
        fun visita(n: Node) {
            val l = n.childNodes
            for (i in 0 until l.length) {
                val c = l.item(i)
                if (c is Element) {
                    if ((c.localName ?: c.nodeName.substringAfter(':')) == nome) r.add(c)
                    visita(c)
                }
            }
        }
        visita(e)
        return r
    }

    private fun lerStrings(xml: ByteArray): List<String> {
        val raiz = doc(xml).documentElement
        return filhos(raiz, "si").map { si -> todos(si, "t").joinToString("") { it.textContent ?: "" } }
    }

    private fun primeiraAba(partes: Map<String, ByteArray>): String? {
        try {
            val wb = partes["xl/workbook.xml"]
            val rels = partes["xl/_rels/workbook.xml.rels"]
            if (wb != null && rels != null) {
                val sheet = todos(doc(wb).documentElement, "sheet").firstOrNull()
                val rid = sheet?.getAttributeNS(
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id"
                )
                if (!rid.isNullOrEmpty()) {
                    val rel = todos(doc(rels).documentElement, "Relationship")
                        .firstOrNull { it.getAttribute("Id") == rid }
                    val alvo = rel?.getAttribute("Target")
                    if (!alvo.isNullOrEmpty()) {
                        val caminho = if (alvo.startsWith("/")) alvo.trimStart('/') else "xl/$alvo"
                        if (partes.containsKey(caminho)) return caminho
                    }
                }
            }
        } catch (_: Exception) { }
        // Plano B: a aba de menor número
        return partes.keys.filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
            .minByOrNull { k -> Regex("(\\d+)").find(k.substringAfterLast('/'))?.value?.toIntOrNull() ?: 9999 }
    }

    private fun indiceColuna(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1)
            else break
        }
        return n - 1
    }

    private fun lerAba(xml: ByteArray, compartilhadas: List<String>): List<List<String>> {
        val raiz = doc(xml).documentElement
        val linhas = ArrayList<List<String>>()
        for (row in todos(raiz, "row")) {
            val valores = ArrayList<String>()
            var proxima = 0
            for (c in filhos(row, "c")) {
                val ref = c.getAttribute("r")
                val col = if (ref.isNullOrEmpty()) proxima else indiceColuna(ref).coerceAtLeast(0)
                proxima = col + 1
                val tipo = c.getAttribute("t")
                val v = filhos(c, "v").firstOrNull()?.textContent ?: ""
                val texto = when (tipo) {
                    "s" -> v.trim().toIntOrNull()?.let { compartilhadas.getOrNull(it) } ?: ""
                    "inlineStr" -> todos(c, "t").joinToString("") { it.textContent ?: "" }
                    "str", "e" -> v
                    "b" -> if (v == "1") "VERDADEIRO" else "FALSO"
                    else -> numero(v)
                }
                while (valores.size < col) valores.add("")
                if (valores.size == col) valores.add(texto) else valores[col] = texto
            }
            linhas.add(valores)
        }
        return linhas
    }

    /** "12345.0" → "12345";  "1.2345E4" → "12345". */
    private fun numero(v: String): String {
        if (v.isEmpty()) return v
        return try {
            BigDecimal(v.trim()).stripTrailingZeros().toPlainString()
        } catch (_: Exception) {
            v
        }
    }

    // ---------------- Sugestão de colunas ----------------

    private val reCodigo = Regex("patrim|tomb[oa]|plaqueta|etiqueta|c[oó]d|n[uú]mero|^n[º°o.]|registro|chapa", RegexOption.IGNORE_CASE)
    private val reDescricao = Regex("descri|denomina|nome|bem|item|especifica|material|produto", RegexOption.IGNORE_CASE)
    private val reLocal = Regex("local|setor|se[cç][aã]o|sala|unidade|depart|lota|ambiente|andar|pr[eé]dio", RegexOption.IGNORE_CASE)

    fun sugerirCodigo(cab: List<String>) = cab.indexOfFirst { reCodigo.containsMatchIn(it) }.coerceAtLeast(0)
    fun sugerirDescricao(cab: List<String>, excluir: Int) =
        cab.indices.firstOrNull { it != excluir && reDescricao.containsMatchIn(cab[it]) } ?: -1
    fun sugerirLocal(cab: List<String>, excluir: Set<Int>) =
        cab.indices.firstOrNull { it !in excluir && reLocal.containsMatchIn(cab[it]) } ?: -1

    /** Posição de cada coluna na planilha (-1 = não tem). */
    data class Colunas(val codigo: Int, val descricao: Int, val local: Int, val alternativo: Int)

    /**
     * Reconhece a planilha padrão pelos títulos da 1ª linha, em qualquer ordem:
     * Patrimônio e/ou Tombamento, Descrição e (opcional) Seção/Setor/Local.
     * Devolve null se os títulos não forem esses; aí o usuário escolhe as colunas.
     */
    fun reconhecerColunas(cab: List<String>): Colunas? {
        val t = cab.map {
            Normalizer.normalize(it, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").trim().lowercase(Locale.ROOT)
        }
        val patrimonio = t.indexOf("patrimonio")
        val tombamento = t.indexOf("tombamento")
        val descricao = t.indexOf("descricao")
        if (descricao < 0 || (patrimonio < 0 && tombamento < 0)) return null
        val local = listOf("secao", "setor", "local").map { t.indexOf(it) }.firstOrNull { it >= 0 } ?: -1
        return if (patrimonio >= 0) Colunas(patrimonio, descricao, local, tombamento)
        else Colunas(tombamento, descricao, local, -1)
    }

    // ---------------- Planilha de patrimônio (PCDF): limpeza automática ----------------

    /** Títulos da base preparada, nesta ordem. */
    val TITULOS_BASE = listOf("Divisão", "Seção", "Tombamento", "Orgão", "Patrimônio", "Descrição")

    /** Resultado da limpeza da planilha. */
    class BasePreparada(
        /** Linha de títulos + itens, com as colunas de [TITULOS_BASE]. */
        val tabela: List<List<String>>,
        /** Linhas com algum conteúdo no arquivo. */
        val linhasArquivo: Int,
        /** Linhas de cabeçalho removidas (títulos do órgão, linha de títulos e títulos repetidos). */
        val linhasCabecalho: Int,
        /** Linhas com dados nas colunas A a D, mas sem número de tombamento (resumo de cada uma). */
        val semTombamento: List<String>,
        /** Linhas sem nada nas colunas A a D: rodapé, totais, assinatura. */
        val outrasIgnoradas: Int,
        /** Tombamentos com 6 dígitos ou menos (ficam sem Orgão). */
        val curtos: List<String>,
        /** Ex.: "A: Divisão · B: Seção · C: Tombamento · D: Descrição". */
        val colunasLidas: String
    ) {
        val itens: Int get() = tabela.size - 1
    }

    private fun semAcento(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").trim().lowercase(Locale.ROOT)

    private fun ehTituloTombamento(c: String) = semAcento(c).let { it.contains("tombamento") && it.length <= 30 }

    /**
     * Prepara a planilha de patrimônio sem o usuário precisar mexer nela:
     *  1. acha a linha de títulos (a que tem "Tombamento") e descarta tudo acima dela;
     *  2. usa só as colunas Divisão, Seção, Tombamento e Descrição (A, B, C e D na planilha padrão);
     *  3. deixa só os números no Tombamento;
     *  4. Orgão = dígitos à esquerda dos 6 últimos; Patrimônio = os 6 últimos dígitos;
     *  5. ignora rodapé, totais e assinatura (linhas sem dados nessas colunas).
     * Devolve null se o arquivo não tiver a coluna Tombamento (aí vale a importação comum).
     */
    fun prepararBase(tabela: List<List<String>>): BasePreparada? {
        val iCab = tabela.take(50).indexOfFirst { l -> l.any { ehTituloTombamento(it) } }
        if (iCab < 0) return null
        val cab = tabela[iCab].map { semAcento(it) }
        val cTomb = tabela[iCab].indexOfFirst { ehTituloTombamento(it) }
        fun col(padrao: Int, vararg nomes: String): Int =
            cab.indexOfFirst { c -> c.isNotEmpty() && nomes.any { c.startsWith(it) } }.takeIf { it >= 0 }
                ?: padrao.takeIf { it != cTomb } ?: -1
        val cDiv = col(0, "divis")
        val cSec = col(1, "secao", "setor", "local")
        val cDesc = col(3, "descri")

        val saida = ArrayList<List<String>>()
        saida.add(TITULOS_BASE)
        var cabecalho = iCab + 1
        var outras = 0
        val semTomb = ArrayList<String>()
        val curtos = ArrayList<String>()
        for (l in tabela.drop(iCab + 1)) {
            fun v(i: Int) = l.getOrElse(i) { "" }.trim()
            val bruto = v(cTomb)
            if (ehTituloTombamento(bruto)) { cabecalho++; continue }      // títulos repetidos (outra página)
            val div = v(cDiv)
            val sec = v(cSec)
            val desc = v(cDesc)
            if (bruto.isEmpty() && div.isEmpty() && sec.isEmpty() && desc.isEmpty()) { outras++; continue }
            val num = bruto.filter { it in '0'..'9' }
            if (num.isEmpty()) {
                semTomb.add(listOf(div, sec, bruto, desc).filter { it.isNotEmpty() }.joinToString(" | ").take(60))
                continue
            }
            if (num.length <= 6) curtos.add(num)
            saida.add(listOf(div, sec, num, num.dropLast(6), num.takeLast(6), desc))
        }
        val lidas = listOf(cDiv to "Divisão", cSec to "Seção", cTomb to "Tombamento", cDesc to "Descrição")
            .joinToString(" · ") { (i, nome) -> (if (i >= 0) letraColuna(i) else "—") + ": " + nome }
        return BasePreparada(saida, tabela.size, cabecalho, semTomb, outras, curtos, lidas)
    }

    /** Tenta adivinhar se a 1ª linha é de títulos (true) ou já é um item (false). */
    fun pareceCabecalho(tabela: List<List<String>>): Boolean {
        val primeira = tabela.firstOrNull() ?: return false
        // Títulos de coluna quase nunca têm números; um nº de patrimônio sempre tem.
        if (primeira.any { c -> c.any { it.isDigit() } }) return false
        if (primeira.any { reCodigo.containsMatchIn(it) || reDescricao.containsMatchIn(it) || reLocal.containsMatchIn(it) })
            return true
        val segunda = tabela.getOrNull(1) ?: return false
        return segunda.any { c -> c.any { it.isDigit() } }
    }

    /** Cria títulos "Coluna A", "Coluna B"… para arquivos sem linha de títulos. */
    fun cabecalhoSintetico(tabela: List<List<String>>): List<String> {
        val n = tabela.take(50).maxOfOrNull { it.size } ?: 1
        return (0 until n).map { "Coluna ${letraColuna(it)}" }
    }

    /** Sem títulos: escolhe pela aparência dos dados (coluna curta e com números = código). */
    fun sugerirCodigoPorConteudo(dados: List<List<String>>): Int {
        val amostra = dados.take(100)
        val n = amostra.maxOfOrNull { it.size } ?: return 0
        var melhor = 0
        var nota = -1.0
        for (i in 0 until n) {
            val vals = amostra.map { it.getOrElse(i) { "" }.trim() }.filter { it.isNotEmpty() }
            if (vals.isEmpty()) continue
            val pareceCodigo = vals.count { v -> v.length <= 25 && v.any { it.isDigit() } && !v.contains(' ') }
            val distintos = vals.toSet().size.toDouble() / vals.size
            val n2 = pareceCodigo.toDouble() / vals.size + distintos
            if (n2 > nota) { nota = n2; melhor = i }
        }
        return melhor
    }

    /** Sem títulos: descrição = coluna com textos mais longos. */
    fun sugerirDescricaoPorConteudo(dados: List<List<String>>, excluir: Int): Int {
        val amostra = dados.take(100)
        val n = amostra.maxOfOrNull { it.size } ?: return -1
        return (0 until n).filter { it != excluir }
            .maxByOrNull { i -> amostra.map { it.getOrElse(i) { "" }.length }.average() }
            ?.takeIf { i -> amostra.any { r -> r.getOrElse(i) { "" }.any { it.isLetter() } } } ?: -1
    }

    fun letraColuna(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.insert(0, ('A' + r)); n = (n - 1) / 26 }
        return sb.toString()
    }

    /** Converte a tabela em itens oficiais, ignorando cabeçalho, vazios e duplicados. */
    fun montarItens(tabela: List<List<String>>, colCodigo: Int, colDesc: Int, colLocal: Int, colAlt: Int = -1): List<ItemOficial> {
        val vistos = HashSet<String>()
        val itens = ArrayList<ItemOficial>()
        for (l in tabela.drop(1)) {
            val cod = l.getOrElse(colCodigo) { "" }.trim()
            if (cod.isEmpty()) continue
            if (!vistos.add(normalizarCodigo(cod))) continue
            itens.add(
                ItemOficial(
                    cod,
                    if (colDesc >= 0) l.getOrElse(colDesc) { "" } else "",
                    if (colLocal >= 0) l.getOrElse(colLocal) { "" } else "",
                    if (colAlt >= 0) l.getOrElse(colAlt) { "" } else ""
                )
            )
        }
        return itens
    }
}
