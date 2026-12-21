package br.patcode.app

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Uma leitura feita pelo app (etiqueta escaneada ou digitada). */
data class ItemPatrimonio(
    val codigo: String,
    val formato: String,
    val dataHora: String,
    val local: String,
    var observacao: String
)

/** Um item da lista oficial de patrimônio importada. */
data class ItemOficial(
    val codigo: String,
    val descricao: String,
    val local: String,
    /** Outro número do mesmo bem (ex.: tombamento completo). A etiqueta pode trazer qualquer um dos dois. */
    val alternativo: String = ""
)

/** Um levantamento (inventário) – ex.: "Prédio A – 2026". */
data class Levantamento(
    val id: String,
    var nome: String,
    val criadoEm: String
)

enum class Situacao(val rotulo: String) {
    LIDO("Lido"),
    ENCONTRADO("Encontrado"),
    NAO_CADASTRADO("Não cadastrado"),
    FALTANDO("Faltando")
}

/** Uma linha mostrada na lista da tela / nos relatórios. */
data class Linha(
    val codigo: String,
    val descricao: String,
    val local: String,
    val dataHora: String,
    val formato: String,
    val observacao: String,
    val situacao: Situacao,
    val leitura: ItemPatrimonio?,
    /** Local do bem na lista oficial (Divisão/Seção); vazio se não estiver na lista. */
    val localOficial: String = ""
)

/**
 * Normaliza o código para comparação: sem espaços, maiúsculo e,
 * se for só número, sem zeros à esquerda ("001234" == "1234").
 */
fun normalizarCodigo(bruto: String): String {
    val t = bruto.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), "")
    return if (t.isNotEmpty() && t.all { it in '0'..'9' }) t.trimStart('0').ifEmpty { "0" } else t
}

/** "05100.003.982" → "5100003982". Devolve "" se o código tiver algo além de números e pontuação. */
fun somenteNumeros(bruto: String): String {
    val t = bruto.trim()
    if (t.none { it in '0'..'9' } || t.any { it !in '0'..'9' && it !in "./- " }) return ""
    return normalizarCodigo(t.filter { it in '0'..'9' })
}

/** Compara as leituras com a lista oficial. */
class Comparacao(leiturasCronologicas: List<ItemPatrimonio>, oficial: List<ItemOficial>) {

    val temLista: Boolean = oficial.isNotEmpty()
    private val mapaOficial = LinkedHashMap<String, ItemOficial>()
    /** Número alternativo → chave em [mapaOficial]. */
    private val alternativos = HashMap<String, String>()

    /** Leituras, da mais recente para a mais antiga. */
    val linhasLidas: List<Linha>
    /** Itens da lista oficial que ainda não foram lidos. */
    val faltando: List<Linha>

    val totalLidos: Int
    val totalOficial: Int
    val encontrados: Int
    val naoCadastrados: Int

    init {
        for (o in oficial) {
            val n = normalizarCodigo(o.codigo)
            if (n.isNotEmpty() && !mapaOficial.containsKey(n)) mapaOficial[n] = o
        }
        for ((chave, o) in mapaOficial) {
            for (a in listOf(normalizarCodigo(o.alternativo), somenteNumeros(o.alternativo), somenteNumeros(o.codigo))) {
                if (a.isNotEmpty() && !mapaOficial.containsKey(a) && !alternativos.containsKey(a)) alternativos[a] = chave
            }
        }
        val lidosNorm = HashSet<String>()
        val lidas = ArrayList<Linha>()
        for (l in leiturasCronologicas.asReversed()) {
            val n = chave(l.codigo)
            lidosNorm.add(n)
            val of = mapaOficial[n]
            val sit = when {
                !temLista -> Situacao.LIDO
                of != null -> Situacao.ENCONTRADO
                else -> Situacao.NAO_CADASTRADO
            }
            lidas.add(
                Linha(
                    codigo = l.codigo,
                    descricao = of?.descricao ?: "",
                    local = l.local.ifBlank { of?.local ?: "" },
                    dataHora = l.dataHora,
                    formato = l.formato,
                    observacao = l.observacao,
                    situacao = sit,
                    leitura = l,
                    localOficial = of?.local ?: ""
                )
            )
        }
        linhasLidas = lidas
        faltando = mapaOficial.filterKeys { it !in lidosNorm }.values.map {
            Linha(it.codigo, it.descricao, it.local, "", "", "", Situacao.FALTANDO, null, it.local)
        }
        totalLidos = leiturasCronologicas.size
        totalOficial = mapaOficial.size
        encontrados = if (temLista) lidosNorm.count { mapaOficial.containsKey(it) } else 0
        naoCadastrados = if (temLista) lidosNorm.count { !mapaOficial.containsKey(it) } else 0
    }

    /** Identifica o bem: o nº de patrimônio e o tombamento completo do mesmo bem dão a mesma chave. */
    fun chave(codigo: String): String {
        val n = normalizarCodigo(codigo)
        if (mapaOficial.containsKey(n)) return n
        alternativos[n]?.let { return it }
        val d = somenteNumeros(codigo)
        if (d.isNotEmpty()) {
            if (mapaOficial.containsKey(d)) return d
            alternativos[d]?.let { return it }
        }
        return n
    }

    fun buscarOficial(codigo: String): ItemOficial? = mapaOficial[chave(codigo)]

    fun percentual(): Int = if (totalOficial == 0) 0 else (encontrados * 100 / totalOficial)
}

/** Leitura e gravação de CSV (separador ";" por padrão, aceita aspas e quebras de linha). */
object Csv {
    const val BOM = "﻿"

    fun escapar(v: String, sep: Char = ';'): String {
        val limpo = v.replace("\r", " ").replace("\n", " ")
        return if (limpo.contains(sep) || limpo.contains('"'))
            "\"" + limpo.replace("\"", "\"\"") + "\"" else limpo
    }

    fun gerar(cabecalho: List<String>, linhas: List<List<String>>): String {
        val sb = StringBuilder(BOM)
        sb.append(cabecalho.joinToString(";") { escapar(it) }).append("\r\n")
        for (l in linhas) sb.append(l.joinToString(";") { escapar(it) }).append("\r\n")
        return sb.toString()
    }

    fun ler(texto: String, sep: Char = ';'): List<List<String>> {
        val linhas = ArrayList<List<String>>()
        var campos = ArrayList<String>()
        val atual = StringBuilder()
        var aspas = false
        val s = texto.removePrefix(BOM)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (aspas) {
                if (ch == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { atual.append('"'); i++ } else aspas = false
                } else atual.append(ch)
            } else {
                when (ch) {
                    '"' -> aspas = true
                    sep -> { campos.add(atual.toString()); atual.setLength(0) }
                    '\r' -> {}
                    '\n' -> {
                        campos.add(atual.toString()); atual.setLength(0)
                        if (!(campos.size == 1 && campos[0].isEmpty())) linhas.add(campos)
                        campos = ArrayList()
                    }
                    else -> atual.append(ch)
                }
            }
            i++
        }
        if (atual.isNotEmpty() || campos.isNotEmpty()) {
            campos.add(atual.toString())
            if (!(campos.size == 1 && campos[0].isEmpty())) linhas.add(campos)
        }
        return linhas
    }
}

/**
 * Guarda os dados no próprio celular, em
 * Android/data/br.patcode.app/files/levantamentos/<id>/
 *   info.txt          nome e data de criação
 *   leituras.csv      etiquetas lidas
 *   lista_oficial.csv lista oficial importada (opcional)
 *   lista_preparada.csv planilha já limpa, para conferência
 */
class Repositorio(val base: File) {

    val pasta: File = File(base, "levantamentos")

    private fun dir(id: String) = File(pasta, id)
    fun arquivoLeituras(id: String) = File(dir(id), "leituras.csv")
    private fun arquivoLista(id: String) = File(dir(id), "lista_oficial.csv")
    private fun arquivoInfo(id: String) = File(dir(id), "info.txt")
    private fun arquivoDataLista(id: String) = File(dir(id), "lista_oficial_data.txt")
    private fun arquivoBase(id: String) = File(dir(id), "lista_preparada.csv")

    /** Converte o arquivo da versão 1.0 (patrimonio.csv) no primeiro levantamento. */
    fun migrarSeNecessario() {
        val antigo = File(base, "patrimonio.csv")
        if (!antigo.exists()) return
        if (listar().isEmpty()) {
            val lv = criar("Levantamento inicial")
            antigo.copyTo(arquivoLeituras(lv.id), overwrite = true)
        }
        antigo.renameTo(File(base, "patrimonio_v1_backup.csv"))
    }

    fun listar(): List<Levantamento> {
        val dirs = pasta.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { obter(it.name) }.sortedByDescending { it.id }
    }

    fun obter(id: String): Levantamento? {
        val f = arquivoInfo(id)
        if (!f.exists()) return null
        val l = f.readText(Charsets.UTF_8).lines()
        return Levantamento(id, l.getOrElse(0) { id }.ifBlank { id }, l.getOrElse(1) { "" })
    }

    fun criar(nome: String): Levantamento {
        var id = "L" + System.currentTimeMillis()
        while (dir(id).exists()) id += "x"
        dir(id).mkdirs()
        val lv = Levantamento(id, nome.trim().ifBlank { "Levantamento" }, agora())
        gravarInfo(lv)
        return lv
    }

    fun renomear(lv: Levantamento, nome: String) {
        lv.nome = nome.trim().ifBlank { lv.nome }
        gravarInfo(lv)
    }

    fun excluir(lv: Levantamento) {
        dir(lv.id).deleteRecursively()
    }

    private fun gravarInfo(lv: Levantamento) {
        dir(lv.id).mkdirs()
        arquivoInfo(lv.id).writeText(lv.nome.replace("\n", " ") + "\n" + lv.criadoEm, Charsets.UTF_8)
    }

    // ---- leituras ----

    fun carregarLeituras(id: String): MutableList<ItemPatrimonio> {
        val f = arquivoLeituras(id)
        if (!f.exists()) return mutableListOf()
        return Csv.ler(f.readText(Charsets.UTF_8)).drop(1)
            .filter { it.isNotEmpty() && it[0].isNotBlank() }
            .map { c ->
                ItemPatrimonio(
                    codigo = c[0],
                    formato = c.getOrElse(1) { "" },
                    dataHora = c.getOrElse(2) { "" },
                    local = c.getOrElse(3) { "" },
                    observacao = c.getOrElse(4) { "" }
                )
            }.toMutableList()
    }

    fun salvarLeituras(id: String, itens: List<ItemPatrimonio>) {
        dir(id).mkdirs()
        arquivoLeituras(id).writeText(
            Csv.gerar(
                listOf("Codigo", "Formato", "DataHora", "Local", "Observacao"),
                itens.map { listOf(it.codigo, it.formato, it.dataHora, it.local, it.observacao) }
            ), Charsets.UTF_8
        )
    }

    // ---- lista oficial ----

    fun carregarLista(id: String): List<ItemOficial> {
        val f = arquivoLista(id)
        if (!f.exists()) return emptyList()
        return Csv.ler(f.readText(Charsets.UTF_8)).drop(1)
            .filter { it.isNotEmpty() && it[0].isNotBlank() }
            .map { ItemOficial(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }, it.getOrElse(3) { "" }) }
    }

    fun salvarLista(id: String, itens: List<ItemOficial>, dataImportacao: String = agora()) {
        dir(id).mkdirs()
        arquivoLista(id).writeText(
            Csv.gerar(listOf("Codigo", "Descricao", "Local", "Alternativo"),
                itens.map { listOf(it.codigo, it.descricao, it.local, it.alternativo) }), Charsets.UTF_8
        )
        arquivoDataLista(id).writeText(dataImportacao, Charsets.UTF_8)
    }

    /** Data/hora em que a lista oficial foi importada ("" se não houver lista). */
    fun dataLista(id: String): String {
        val f = arquivoDataLista(id)
        if (f.exists()) return f.readText(Charsets.UTF_8).trim()
        val lista = arquivoLista(id)      // listas importadas antes da versão 2.4
        if (!lista.exists()) return ""
        return SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR")).format(Date(lista.lastModified()))
    }

    fun removerLista(id: String) {
        arquivoLista(id).delete()
        arquivoDataLista(id).delete()
        arquivoBase(id).delete()
    }

    /** Guarda a planilha já limpa (Divisão, Seção, Tombamento, Orgão, Patrimônio, Descrição); null apaga. */
    fun salvarBasePreparada(id: String, tabela: List<List<String>>?) {
        val f = arquivoBase(id)
        if (tabela == null) { f.delete(); return }
        dir(id).mkdirs()
        f.writeText(Csv.gerar(tabela[0], tabela.drop(1)), Charsets.UTF_8)
    }

    /** Planilha limpa da última importação (1ª linha = títulos), ou null se não houver. */
    fun carregarBasePreparada(id: String): List<List<String>>? {
        val f = arquivoBase(id)
        if (!f.exists()) return null
        return Csv.ler(f.readText(Charsets.UTF_8)).takeIf { it.size > 1 }
    }

    companion object {
        fun agora(): String = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR")).format(Date())
    }
}
