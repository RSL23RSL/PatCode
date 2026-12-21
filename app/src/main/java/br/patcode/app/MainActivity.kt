package br.patcode.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.media.AudioManager
import android.media.ToneGenerator
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private enum class Filtro { LIDOS, ENCONTRADOS, FALTANDO, NAO_CADASTRADOS }
    private enum class Formato(val rotulo: String, val ext: String, val mime: String) {
        XLSX("Planilha Excel (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
        PDF("Relatório PDF", "pdf", "application/pdf"),
        CSV("Arquivo CSV", "csv", "text/csv"),
        TEXTO("Texto na mensagem", "txt", "text/plain")
    }

    private lateinit var repo: Repositorio
    private lateinit var lev: Levantamento
    private val leituras = mutableListOf<ItemPatrimonio>()     // ordem cronológica
    private var oficial: List<ItemOficial> = emptyList()
    private var dataListaOficial = ""
    private var comp = Comparacao(emptyList(), emptyList())

    private val visiveis = mutableListOf<Linha>()
    private lateinit var adapter: ItensAdapter
    private var filtro = Filtro.LIDOS
    private var filtroLocal: String? = null
    private var busca = ""

    private lateinit var txtLevantamento: TextView
    private lateinit var editLocal: EditText
    private lateinit var checkContinuo: CheckBox
    private lateinit var checkLanterna: CheckBox
    private lateinit var txtResumoLista: TextView
    private lateinit var progresso: LinearProgressIndicator
    private lateinit var btnImportar: MaterialButton
    private lateinit var btnFiltroLocal: MaterialButton
    private lateinit var scrollFiltros: View
    private lateinit var chipLidos: Chip
    private lateinit var chipEncontrados: Chip
    private lateinit var chipFaltando: Chip
    private lateinit var chipNaoCadastrados: Chip
    private lateinit var txtVazio: TextView
    private lateinit var lista: RecyclerView

    private val prefs by lazy { getSharedPreferences("patcode", MODE_PRIVATE) }

    // ---------------- Contratos (câmera, arquivos, telas) ----------------

    private val leitor = registerForActivityResult(ScanContract()) { r ->
        val conteudo = r.contents ?: return@registerForActivityResult   // voltou sem ler: encerra
        processarCodigo(conteudo, r.formatName ?: "", vindoDaCamera = true)
    }

    private val seletorLista = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lerListaOficial(uri)
    }

    private var bytesPendentes: ByteArray? = null
    private val salvarXlsx = registerForActivityResult(
        ActivityResultContracts.CreateDocument(Formato.XLSX.mime)) { gravarCopia(it) }
    private val salvarPdf = registerForActivityResult(
        ActivityResultContracts.CreateDocument(Formato.PDF.mime)) { gravarCopia(it) }
    private val salvarCsv = registerForActivityResult(
        ActivityResultContracts.CreateDocument(Formato.CSV.mime)) { gravarCopia(it) }

    private val telaLevantamentos = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { r ->
        val id = r.data?.getStringExtra(LevantamentosActivity.EXTRA_ID)
        if (r.resultCode == RESULT_OK && id != null) {
            prefs.edit().putString("levantamento", id).apply()
        }
        carregarLevantamento()
        if (r.data?.getBooleanExtra(LevantamentosActivity.EXTRA_NOVO, false) == true) {
            perguntarImportarNovo()
        }
    }

    // ---------------- Ciclo de vida ----------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        title = "PatCode – Patrimônio"

        repo = Repositorio(getExternalFilesDir(null) ?: filesDir)
        repo.migrarSeNecessario()

        txtLevantamento = findViewById(R.id.txtLevantamento)
        editLocal = findViewById(R.id.editLocal)
        checkContinuo = findViewById(R.id.checkContinuo)
        checkLanterna = findViewById(R.id.checkLanterna)
        txtResumoLista = findViewById(R.id.txtResumoLista)
        progresso = findViewById(R.id.progresso)
        btnImportar = findViewById(R.id.btnImportar)
        btnFiltroLocal = findViewById(R.id.btnFiltroLocal)
        scrollFiltros = findViewById(R.id.scrollFiltros)
        chipLidos = findViewById(R.id.chipLidos)
        chipEncontrados = findViewById(R.id.chipEncontrados)
        chipFaltando = findViewById(R.id.chipFaltando)
        chipNaoCadastrados = findViewById(R.id.chipNaoCadastrados)
        txtVazio = findViewById(R.id.txtVazio)
        lista = findViewById(R.id.lista)

        editLocal.filters = arrayOf<InputFilter>(InputFilter.AllCaps())   // sempre maiúsculas
        editLocal.setText((prefs.getString("local", "") ?: "").uppercase())
        checkContinuo.isChecked = prefs.getBoolean("continuo", false)
        checkLanterna.isChecked = prefs.getBoolean("lanterna", false)

        adapter = ItensAdapter(visiveis) { linha -> aoTocarLinha(linha) }
        lista.layoutManager = LinearLayoutManager(this)
        lista.adapter = adapter

        findViewById<View>(R.id.btnEscanear).setOnClickListener { iniciarLeitura() }
        findViewById<View>(R.id.btnDigitar).setOnClickListener { digitarCodigo() }
        findViewById<View>(R.id.btnLimpar).setOnClickListener { limparLeituras() }
        findViewById<View>(R.id.btnCompartilhar).setOnClickListener { escolherFormato(compartilhar = true) }
        findViewById<View>(R.id.btnLevantamentos).setOnClickListener { abrirLevantamentos() }
        btnImportar.setOnClickListener { importarLista() }
        btnFiltroLocal.setOnClickListener { escolherFiltroLocal() }

        findViewById<ChipGroup>(R.id.grupoFiltros).setOnCheckedStateChangeListener { _, ids ->
            filtro = when (ids.firstOrNull()) {
                R.id.chipEncontrados -> Filtro.ENCONTRADOS
                R.id.chipFaltando -> Filtro.FALTANDO
                R.id.chipNaoCadastrados -> Filtro.NAO_CADASTRADOS
                else -> Filtro.LIDOS
            }
            aplicarFiltros()
        }
        findViewById<EditText>(R.id.editBusca).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                busca = s?.toString()?.trim() ?: ""
                aplicarFiltros()
            }
        })

        carregarLevantamento()
        if (!prefs.getBoolean("ajuda_vista", false)) {
            prefs.edit().putBoolean("ajuda_vista", true).apply()
            mostrarAjuda()
        }
    }

    // ---------------- Alerta sonoro: item não encontrado ----------------

    private var tom: ToneGenerator? = null
    private val handlerSom = Handler(Looper.getMainLooper())

    /** 3 bipes, pausa de 1 segundo, mais 3 bipes. */
    private fun bipesNaoEncontrado() {
        val gerador = tom ?: try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 100).also { tom = it }
        } catch (e: RuntimeException) {
            null
        }
        if (gerador == null) return
        handlerSom.removeCallbacksAndMessages(null)
        val atrasoInicial = 300L      // deixa terminar o bipe normal do leitor
        val duracao = 150             // cada bipe: 150 ms
        val passo = 250L              // 150 ms de som + 100 ms de silêncio
        val grupo2 = atrasoInicial + 2 * passo + duracao + 1000L   // 1 s após o fim do 1º grupo
        for (inicio in longArrayOf(atrasoInicial, grupo2)) {
            for (k in 0 until 3) {
                handlerSom.postDelayed({
                    try { gerador.startTone(ToneGenerator.TONE_PROP_BEEP, duracao) } catch (_: Exception) { }
                }, inicio + k * passo)
            }
        }
    }

    override fun onDestroy() {
        handlerSom.removeCallbacksAndMessages(null)
        tom?.release()
        tom = null
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        prefs.edit()
            .putString("local", editLocal.text.toString().trim().uppercase())
            .putBoolean("continuo", checkContinuo.isChecked)
            .putBoolean("lanterna", checkLanterna.isChecked)
            .apply()
    }

    // ---------------- Levantamento atual ----------------

    private fun carregarLevantamento() {
        val id = prefs.getString("levantamento", null)
        lev = id?.let { repo.obter(it) }
            ?: repo.listar().firstOrNull()
            ?: repo.criar("Levantamento 1")
        prefs.edit().putString("levantamento", lev.id).apply()
        leituras.clear()
        leituras.addAll(repo.carregarLeituras(lev.id))
        oficial = repo.carregarLista(lev.id)
        dataListaOficial = repo.dataLista(lev.id)
        filtroLocal = null
        atualizarTela()
    }

    private fun abrirLevantamentos() {
        telaLevantamentos.launch(
            Intent(this, LevantamentosActivity::class.java).putExtra(LevantamentosActivity.EXTRA_ATUAL, lev.id)
        )
    }

    private fun perguntarImportarNovo() {
        dialogo()
            .setTitle("Levantamento criado")
            .setMessage("Você tem a lista oficial de patrimônio deste local?\n\n" +
                    "Importe agora, ANTES de começar a escanear: assim o app avisa na hora se o item " +
                    "consta ou não na lista e mostra o que está faltando.\n\n" +
                    "Se preferir, dá para importar depois pelo menu ⋮.")
            .setPositiveButton("Importar lista") { _, _ -> importarLista() }
            .setNegativeButton("Agora não", null)
            .show()
    }

    // ---------------- Tela ----------------

    private fun atualizarTela() {
        comp = Comparacao(leituras, oficial)
        txtLevantamento.text = "📁 ${lev.nome}"
        supportActionBar?.subtitle = null

        if (comp.temLista) {
            val importadaEm = if (dataListaOficial.isNotBlank()) " – importada em ${dataListaOficial.take(16)}" else ""
            txtResumoLista.text = "Lista oficial: ${comp.totalOficial} itens$importadaEm"
            progresso.visibility = View.VISIBLE
            progresso.setProgressCompat(comp.percentual(), false)
            btnImportar.visibility = View.VISIBLE
            btnImportar.text = "🔄 Reimportar lista oficial"
            scrollFiltros.visibility = View.VISIBLE
        } else {
            txtResumoLista.text = "${comp.totalLidos} itens lidos. Sem lista oficial: importe a lista " +
                    "para conferir o que foi encontrado e o que está faltando."
            progresso.visibility = View.GONE
            btnImportar.visibility = View.VISIBLE
            btnImportar.text = "Importar lista oficial"
            scrollFiltros.visibility = View.GONE
            if (filtro != Filtro.LIDOS) chipLidos.isChecked = true
            filtro = Filtro.LIDOS
        }
        // Lidos, Encontrados e Faltando: % da lista oficial. Não cadastrados: % dos itens lidos.
        fun pct(n: Int, base: Int) = if (base == 0) 0 else Math.round(n * 100.0 / base).toInt()
        val pEncontrados = comp.percentual()                      // o mesmo da barra de progresso
        val pFaltando = if (comp.totalOficial == 0) 0 else 100 - pEncontrados
        chipLidos.text = "Lidos: ${comp.totalLidos} (${pct(comp.totalLidos, comp.totalOficial)}%)"
        chipEncontrados.text = "Encontrados: ${comp.encontrados} ($pEncontrados%)"
        chipFaltando.text = "Faltando: ${comp.faltando.size} ($pFaltando%)"
        chipNaoCadastrados.text = "Não cadastrados: ${comp.naoCadastrados} (${pct(comp.naoCadastrados, comp.encontrados + comp.naoCadastrados)}%)"
        aplicarFiltros()
    }

    private fun aplicarFiltros() {
        val base = when (filtro) {
            Filtro.LIDOS -> comp.linhasLidas
            Filtro.ENCONTRADOS -> comp.linhasLidas.filter { it.situacao == Situacao.ENCONTRADO }
            Filtro.NAO_CADASTRADOS -> comp.linhasLidas.filter { it.situacao == Situacao.NAO_CADASTRADO }
            Filtro.FALTANDO -> comp.faltando
        }
        val local = filtroLocal
        val termo = busca
        val filtradas = base.filter { l ->
            (local == null || l.local.trim().equals(local, ignoreCase = true)) &&
                    (termo.isEmpty() || l.codigo.contains(termo, true) || l.descricao.contains(termo, true) ||
                            l.observacao.contains(termo, true) || l.local.contains(termo, true))
        }
        visiveis.clear()
        visiveis.addAll(filtradas)
        adapter.notifyDataSetChanged()

        btnFiltroLocal.text = if (local == null) "Local: todos" else "Local: $local"
        txtVazio.visibility = if (visiveis.isEmpty()) View.VISIBLE else View.GONE
        txtVazio.text = when {
            leituras.isEmpty() && filtro != Filtro.FALTANDO ->
                "Nenhuma etiqueta lida ainda.\nToque no botão 📷 para começar."
            filtro == Filtro.FALTANDO && local == null && termo.isEmpty() -> "🎉 Nenhum item faltando!"
            else -> "Nenhum item corresponde ao filtro."
        }
    }

    private fun escolherFiltroLocal() {
        val locais = (leituras.map { it.local } + oficial.map { it.local })
            .map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        if (locais.isEmpty()) {
            toast("Nenhum local informado ainda")
            return
        }
        val opcoes = arrayOf("Todos os locais") + locais.toTypedArray()
        val marcado = filtroLocal?.let { f -> locais.indexOfFirst { it.equals(f, true) } + 1 } ?: 0
        dialogo()
            .setTitle("Filtrar por local")
            .setSingleChoiceItems(opcoes, marcado) { d, i ->
                filtroLocal = if (i == 0) null else locais[i - 1]
                aplicarFiltros()
                d.dismiss()
            }
            .show()
    }

    // ---------------- Leitura ----------------

    private fun iniciarLeitura() {
        val dica = when {
            comp.temLista -> "Encontrados ${comp.encontrados} de ${comp.totalOficial}" +
                    if (checkContinuo.isChecked) " – volte para encerrar" else ""
            checkContinuo.isChecked -> "Leitura contínua (${leituras.size} itens) – volte para encerrar"
            else -> "Aponte para o código de barras da etiqueta"
        }
        val opcoes = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.CODE_128)      // só o formato das etiquetas: evita leituras falsas
            setPrompt(dica)
            setBeepEnabled(true)
            setOrientationLocked(true)
            setTorchEnabled(checkLanterna.isChecked)
            setCaptureActivity(CaptureActivityPortrait::class.java)
        }
        leitor.launch(opcoes)
    }

    private fun processarCodigo(bruto: String, formato: String, vindoDaCamera: Boolean) {
        val codigo = bruto.trim()
        if (codigo.isEmpty()) return
        val continuo = vindoDaCamera && checkContinuo.isChecked
        // Etiqueta de patrimônio só tem números (com ou sem pontos): outra coisa é leitura falsa.
        if (vindoDaCamera && !codigoValido(codigo)) {
            avisoTopo("⚠ Leitura inválida ignorada")
            lerNovamente()
            return
        }
        val chave = comp.chave(codigo)

        if (leituras.any { comp.chave(it.codigo) == chave }) {
            if (continuo) {
                avisoTopo("⚠ $codigo já foi lido – ignorado")
                lerNovamente()
            } else {
                dialogo()
                    .setTitle("Código já lido")
                    .setMessage("O patrimônio $codigo já está neste levantamento. Registrar novamente?")
                    .setPositiveButton("Registrar") { _, _ -> adicionar(codigo, formato, null) }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            return
        }
        adicionar(codigo, formato, null)
        if (continuo) lerNovamente()
    }

    private fun codigoValido(c: String) = c.any { it in '0'..'9' } && c.all { it in '0'..'9' || it in "./- " }

    private fun lerNovamente() {
        Handler(Looper.getMainLooper()).postDelayed({ iniciarLeitura() }, 500)
    }

    private fun adicionar(codigo: String, formato: String, localPadrao: String?) {
        val local = editLocal.text.toString().trim().uppercase().ifBlank { localPadrao ?: "" }
        leituras.add(ItemPatrimonio(codigo, formato.replace('_', ' '), Repositorio.agora(), local, ""))
        repo.salvarLeituras(lev.id, leituras)
        atualizarTela()
        lista.scrollToPosition(0)

        if (comp.temLista) {
            val of = comp.buscarOficial(codigo)
            if (of != null) avisoTopo("✔ $codigo" + if (of.descricao.isNotBlank()) " – ${of.descricao}" else "")
            else {
                avisoTopo("⚠ $codigo NÃO consta na lista oficial")
                bipesNaoEncontrado()
            }
        } else if (!checkContinuo.isChecked) {
            avisoTopo("✔ $codigo registrado")
        }
    }

    private fun digitarCodigo() {
        val campo = EditText(this).apply {
            hint = "Número do patrimônio"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        dialogo()
            .setTitle("Digitar código")
            .setMessage("Use quando a etiqueta estiver danificada ou ilegível.")
            .setView(comMargem(campo))
            .setPositiveButton("Adicionar") { _, _ ->
                processarCodigo(campo.text.toString(), "DIGITADO", vindoDaCamera = false)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------- Itens ----------------

    private fun aoTocarLinha(linha: Linha) {
        val leitura = linha.leitura
        if (leitura == null) {
            // Item faltando: permite marcar como encontrado manualmente
            dialogo()
                .setTitle(linha.codigo)
                .setMessage(listOf(linha.descricao, if (linha.local.isNotBlank()) "Local oficial: ${linha.local}" else "")
                    .filter { it.isNotBlank() }.joinToString("\n") + "\n\nEste item ainda não foi lido.")
                .setPositiveButton("Marcar como encontrado") { _, _ ->
                    adicionar(linha.codigo, "MANUAL", linha.local)
                }
                .setNegativeButton("Fechar", null)
                .show()
            return
        }
        val campo = EditText(this).apply {
            hint = "Observação (estado, responsável…)"
            setText(leitura.observacao)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val info = buildString {
            if (linha.descricao.isNotBlank()) append(linha.descricao).append('\n')
            append("Situação: ").append(linha.situacao.rotulo).append('\n')
            append(leitura.dataHora).append('\n')
            if (linha.localOficial.isNotBlank()) append("Divisão/Seção (lista): ").append(linha.localOficial).append('\n')
            append("Local digitado: ").append(leitura.local.ifBlank { "—" }).append('\n')
            append("Formato: ").append(leitura.formato)
        }
        dialogo()
            .setTitle(leitura.codigo)
            .setMessage(info)
            .setView(comMargem(campo))
            .setPositiveButton("Salvar") { _, _ ->
                leitura.observacao = campo.text.toString().trim()
                repo.salvarLeituras(lev.id, leituras)
                atualizarTela()
            }
            .setNeutralButton("Excluir") { _, _ -> confirmarExclusao(leitura) }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun confirmarExclusao(item: ItemPatrimonio) {
        val desc = comp.buscarOficial(item.codigo)?.descricao ?: ""
        dialogo()
            .setTitle("Confirmar exclusão")
            .setMessage("Excluir a leitura abaixo?\n\n${item.codigo}" +
                    (if (desc.isNotBlank()) " – $desc" else "") +
                    "\n${item.dataHora}" + (if (item.local.isNotBlank()) " · ${item.local}" else "") +
                    "\n\nEssa ação não pode ser desfeita.")
            .setPositiveButton("Sim, excluir") { _, _ ->
                val i = leituras.indexOfFirst { it === item }
                if (i >= 0) leituras.removeAt(i)
                repo.salvarLeituras(lev.id, leituras)
                atualizarTela()
                toast("Leitura ${item.codigo} excluída")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Botão "Limpar": apagar uma leitura escolhida ou todas, sempre com confirmação. */
    private fun limparLeituras() {
        if (leituras.isEmpty()) {
            toast("Não há leituras para apagar neste levantamento")
            return
        }
        dialogo()
            .setTitle("Limpar leituras – ${lev.nome}")
            .setItems(arrayOf(
                "Escolher UMA leitura para apagar",
                "Apagar TODAS as leituras (${leituras.size})"
            )) { _, i ->
                if (i == 0) escolherLeituraParaApagar() else confirmarApagarTodas()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun escolherLeituraParaApagar() {
        val itens = leituras.asReversed().toList()          // mais recente primeiro
        val rotulos = itens.map { l ->
            val desc = comp.buscarOficial(l.codigo)?.descricao ?: ""
            buildString {
                append(l.codigo)
                if (desc.isNotBlank()) append(" – ").append(desc.take(30))
                append("\n   ").append(l.dataHora.take(16))
                if (l.local.isNotBlank()) append(" · ").append(l.local)
            }
        }.toTypedArray()
        dialogo()
            .setTitle("Toque na leitura que deseja apagar")
            .setItems(rotulos) { _, i -> confirmarExclusao(itens[i]) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmarApagarTodas() {
        val n = leituras.size
        dialogo()
            .setTitle("Apagar TODAS as leituras?")
            .setMessage("Todas as $n leituras de \"${lev.nome}\" serão apagadas.\n\n" +
                    "A lista oficial importada é mantida.\n" +
                    "Essa ação não pode ser desfeita. Se precisar dos dados, toque em Cancelar " +
                    "e compartilhe o relatório antes.")
            .setPositiveButton("Sim, apagar todas") { _, _ ->
                leituras.clear()
                repo.salvarLeituras(lev.id, leituras)
                atualizarTela()
                toast("$n leituras apagadas")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------- Lista oficial ----------------

    private fun importarLista() {
        if (oficial.isNotEmpty()) {
            dialogo()
                .setTitle("⚠ Reimportar lista oficial")
                .setMessage("Este levantamento já tem uma lista oficial com ${oficial.size} itens.\n\n" +
                        "Ao continuar, o ARQUIVO ANTIGO SERÁ APAGADO e substituído pelo novo arquivo " +
                        "que você escolher.\n\n" +
                        "• O antigo só é apagado depois que o novo for lido e as colunas definidas. " +
                        "Se você cancelar no meio, nada muda.\n" +
                        "• As leituras já feitas são mantidas e conferidas com a nova lista.\n\n" +
                        "Deseja apagar a lista antiga e importar a nova?")
                .setPositiveButton("Sim, apagar e importar") { _, _ -> abrirSeletor() }
                .setNegativeButton("Cancelar", null)
                .show()
        } else {
            abrirSeletor()
        }
    }

    private fun abrirSeletor() {
        toast("Escolha o arquivo da lista oficial (.xlsx ou .csv)")
        seletorLista.launch(arrayOf("*/*"))
    }

    private fun lerListaOficial(uri: Uri) {
        toast("Lendo arquivo…")
        Thread {
            val resultado: Result<Pair<List<List<String>>, ImportadorLista.BasePreparada?>> = runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Não foi possível abrir o arquivo.")
                val tabela = ImportadorLista.lerTabela(bytes)
                tabela to ImportadorLista.prepararBase(tabela)      // limpeza automática da planilha
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                resultado.onSuccess { (tabela, base) ->
                    if (tabela.isEmpty()) {
                        erro("O arquivo está vazio.")
                    } else if (base != null && base.itens > 0) {
                        concluirImportacaoBase(base)                   // planilha de patrimônio: nada a perguntar
                    } else if (base != null) {
                        erro("Encontrei a coluna Tombamento, mas nenhuma linha abaixo dela tem número de tombamento.")
                    } else {
                        val c = ImportadorLista.reconhecerColunas(tabela[0])
                        if (c != null && tabela.size > 1) {      // planilha padrão: importa sem perguntar nada
                            importSemCabecalho = false
                            concluirImportacao(tabela, c.codigo, c.descricao, c.local, c.alternativo, automatica = true)
                        } else {
                            perguntarCabecalho(tabela)
                        }
                    }
                }.onFailure { e ->
                    erro(e.message ?: "Arquivo inválido. Use .xlsx ou .csv.")
                }
            }
        }.start()
    }

    /** O arquivo pode ou não ter uma linha de títulos: o usuário confirma. */
    private var importSemCabecalho = false

    private fun perguntarCabecalho(bruta: List<List<String>>) {
        val primeira = bruta[0].mapIndexed { i, v -> "${ImportadorLista.letraColuna(i)}: ${v.take(30)}" }
            .filter { !it.endsWith(": ") }.take(6).joinToString("\n")
        val sugestao = ImportadorLista.pareceCabecalho(bruta)
        fun seguir(temCabecalho: Boolean) {
            importSemCabecalho = !temCabecalho
            val tabela = if (temCabecalho) bruta else listOf(ImportadorLista.cabecalhoSintetico(bruta)) + bruta
            if (tabela.size < 2) {
                erro("O arquivo não tem nenhum item além da linha de títulos.")
            } else {
                escolherColunaCodigo(tabela)
            }
        }
        dialogo()
            .setTitle("A 1ª linha é título ou item?")
            .setMessage("O arquivo tem ${bruta.size} linhas. A primeira linha é:\n\n$primeira\n\n" +
                    "• Se for o nome das colunas (ex.: \"Patrimônio\", \"Descrição\"), toque em TÍTULO – ela não será importada.\n" +
                    "• Se já for um bem (um número de patrimônio), toque em ITEM – ela será importada.\n\n" +
                    "Sugestão do app: " + if (sugestao) "TÍTULO" else "ITEM")
            .setPositiveButton(if (sugestao) "É TÍTULO" else "É ITEM") { _, _ -> seguir(sugestao) }
            .setNegativeButton(if (sugestao) "É ITEM" else "É TÍTULO") { _, _ -> seguir(!sugestao) }
            .setNeutralButton("Cancelar", null)
            .show()
    }

    private fun nomesColunas(tabela: List<List<String>>): List<String> {
        val cab = tabela[0]
        val n = tabela.take(50).maxOf { it.size }
        return (0 until n).map { i ->
            val titulo = if (importSemCabecalho) "" else cab.getOrElse(i) { "" }.ifBlank { "(sem título)" }
            val exemplo = tabela.drop(1).map { it.getOrElse(i) { "" } }.firstOrNull { it.isNotBlank() } ?: ""
            "Coluna ${ImportadorLista.letraColuna(i)}" + (if (titulo.isNotEmpty()) ": $titulo" else "") +
                    if (exemplo.isNotEmpty()) "  (ex.: ${exemplo.take(25)})" else ""
        }
    }

    private fun escolherColunaCodigo(tabela: List<List<String>>) {
        val nomes = nomesColunas(tabela)
        val sug = if (importSemCabecalho) ImportadorLista.sugerirCodigoPorConteudo(tabela.drop(1))
                  else ImportadorLista.sugerirCodigo(tabela[0])
        var escolha = sug.coerceIn(0, nomes.size - 1)
        dialogo()
            .setTitle("1/3 – Coluna do Nº de patrimônio")
            .setSingleChoiceItems(nomes.toTypedArray(), escolha) { _, i -> escolha = i }
            .setPositiveButton("Próximo") { _, _ -> escolherColunaDescricao(tabela, escolha) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun escolherColunaDescricao(tabela: List<List<String>>, colCodigo: Int) {
        val nomes = listOf("— Nenhuma —") + nomesColunas(tabela)
        var escolha = (if (importSemCabecalho) ImportadorLista.sugerirDescricaoPorConteudo(tabela.drop(1), colCodigo)
                       else ImportadorLista.sugerirDescricao(tabela[0], colCodigo)) + 1
        dialogo()
            .setTitle("2/3 – Coluna da descrição do bem")
            .setSingleChoiceItems(nomes.toTypedArray(), escolha) { _, i -> escolha = i }
            .setPositiveButton("Próximo") { _, _ -> escolherColunaLocal(tabela, colCodigo, escolha - 1) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun escolherColunaLocal(tabela: List<List<String>>, colCodigo: Int, colDesc: Int) {
        val nomes = listOf("— Nenhuma —") + nomesColunas(tabela)
        var escolha = if (importSemCabecalho) 0
                      else ImportadorLista.sugerirLocal(tabela[0], setOf(colCodigo, colDesc)) + 1
        dialogo()
            .setTitle("3/3 – Coluna do local / setor (opcional)")
            .setSingleChoiceItems(nomes.toTypedArray(), escolha) { _, i -> escolha = i }
            .setPositiveButton("Importar") { _, _ -> concluirImportacao(tabela, colCodigo, colDesc, escolha - 1) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun concluirImportacao(
        tabela: List<List<String>>, colCodigo: Int, colDesc: Int, colLocal: Int,
        colAlt: Int = -1, automatica: Boolean = false
    ) {
        val itens = ImportadorLista.montarItens(tabela, colCodigo, colDesc, colLocal, colAlt)
        if (itens.isEmpty()) {
            erro("Nenhum código encontrado na coluna escolhida.")
            return
        }
        val antigos = oficial.size
        if (antigos > 0) repo.removerLista(lev.id)      // apaga o arquivo antigo
        repo.salvarLista(lev.id, itens)                 // grava o novo
        repo.salvarBasePreparada(lev.id, null)
        oficial = itens
        dataListaOficial = repo.dataLista(lev.id)
        atualizarTela()
        // Resumo detalhado para conferência com a planilha
        val dados = tabela.drop(1)
        val vazias = dados.count { it.getOrElse(colCodigo) { "" }.isBlank() }
        val contagem = HashMap<String, Int>()
        dados.map { it.getOrElse(colCodigo) { "" }.trim() }.filter { it.isNotEmpty() }
            .forEach { val n = normalizarCodigo(it); contagem[n] = (contagem[n] ?: 0) + 1 }
        val repetidos = contagem.filterValues { it > 1 }
        val qtdRepetidas = repetidos.values.sumOf { it - 1 }
        val resumo = buildString {
            if (antigos > 0) append("Lista antiga ($antigos itens) apagada.\n\n")
            append("Linhas de itens no arquivo: ${dados.size}")
            append(if (importSemCabecalho) " (sem linha de título)\n" else " (+1 linha de título, não importada)\n")
            append("✔ Itens importados: ${itens.size}\n")
            if (vazias > 0) append("• Linhas sem código (ignoradas): $vazias\n")
            if (qtdRepetidas > 0) {
                append("• Códigos repetidos (ignorados): $qtdRepetidas\n   ")
                append(repetidos.keys.take(5).joinToString(", "))
                if (repetidos.size > 5) append("…")
                append('\n')
            }
            if (automatica) {
                append("\nColunas reconhecidas:\n")
                listOf("Código" to colCodigo, "Também aceita" to colAlt, "Descrição" to colDesc, "Local" to colLocal)
                    .filter { it.second >= 0 }
                    .forEach { (uso, i) -> append("• $uso: ${tabela[0][i]} (${ImportadorLista.letraColuna(i)})\n") }
            }
        }
        val aviso = dialogo()
            .setTitle(if (antigos > 0) "Lista reimportada ✔" else "Lista importada ✔")
            .setMessage(resumo + "\nLevantamento: \"${lev.nome}\"" +
                    "\n\nAgora é só escanear. Use os filtros Encontrados / Faltando / Não cadastrados para conferir.")
            .setPositiveButton("OK", null)
        if (automatica) aviso.setNeutralButton("Trocar colunas") { _, _ -> perguntarCabecalho(tabela) }
        aviso.setNegativeButton("Ver dados importados") { _, _ -> verListaOficial() }
        aviso.show()
    }

    /** Importa a planilha de patrimônio já limpa e mostra a confirmação. */
    private fun concluirImportacaoBase(base: ImportadorLista.BasePreparada) {
        val t = base.tabela                 // Divisão, Seção, Tombamento, Orgão, Patrimônio, Descrição
        // Código = Tombamento (único); o Patrimônio (6 dígitos) também é aceito na leitura.
        // Local do bem = Divisão/Seção (ex.: DGI/SGTIC), mostrado abaixo de cada item lido.
        val comLocal = t.mapIndexed { i, r ->
            r + (if (i == 0) "Local" else listOf(r[0], r[1]).filter { it.isNotBlank() }.joinToString("/"))
        }
        val itens = ImportadorLista.montarItens(comLocal, 2, 5, 6, 4)
        val antigos = oficial.size
        if (antigos > 0) repo.removerLista(lev.id)      // apaga a lista antiga
        repo.salvarLista(lev.id, itens)
        repo.salvarBasePreparada(lev.id, t)
        oficial = itens
        dataListaOficial = repo.dataLista(lev.id)
        atualizarTela()

        val dados = t.drop(1)
        val repetidos = dados.size - itens.size
        val orgaos = dados.groupingBy { it[3].ifEmpty { "(vazio)" } }.eachCount()
            .entries.sortedByDescending { it.value }
        val patrimonioDuplo = dados.groupBy { normalizarCodigo(it[4]) }
            .filterValues { g -> g.map { normalizarCodigo(it[2]) }.toSet().size > 1 }.keys
        val resumo = buildString {
            if (antigos > 0) append("Lista antiga ($antigos itens) apagada e substituída.\n\n")
            append("Arquivo lido: ${base.linhasArquivo} linhas com conteúdo\n")
            append("• Cabeçalho removido: ${base.linhasCabecalho} linhas\n")
            if (base.outrasIgnoradas > 0)
                append("• Linhas sem dados nas colunas da lista (rodapé, totais, assinatura): ${base.outrasIgnoradas}\n")
            if (base.semTombamento.isNotEmpty()) {
                append("• ⚠ Linhas sem nº de tombamento (ignoradas): ${base.semTombamento.size}\n")
                base.semTombamento.take(3).forEach { append("   – ").append(it).append('\n') }
            }
            if (repetidos > 0) append("• ⚠ Tombamentos repetidos (ignorados): $repetidos\n")
            append("\n✔ Itens importados: ${itens.size}\n\n")
            append("Colunas lidas: ${base.colunasLidas}\n")
            append("Tombamento: só números · Orgão: dígitos à esquerda · Patrimônio: 6 últimos dígitos\n")
            append("Orgãos: ").append(orgaos.joinToString(", ") { "${it.key} (${it.value})" }).append('\n')
            if (base.curtos.isNotEmpty())
                append("⚠ Tombamentos com 6 dígitos ou menos (sem Orgão): ${base.curtos.size} – ex.: " +
                        base.curtos.take(3).joinToString(", ") + "\n")
            if (patrimonioDuplo.isNotEmpty())
                append("⚠ Mesmo patrimônio em órgãos diferentes: ${patrimonioDuplo.take(3).joinToString(", ")}. " +
                        "Nesses itens, leia o tombamento completo.\n")
            append("\nLevantamento: \"${lev.nome}\"\n\nToque em VER DADOS IMPORTADOS para conferir a base.")
        }
        dialogo()
            .setTitle(if (antigos > 0) "✔ Lista reimportada com sucesso" else "✔ Importação concluída com sucesso")
            .setMessage(resumo)
            .setPositiveButton("OK", null)
            .setNeutralButton("Ver dados importados") { _, _ -> verListaOficial() }
            .show()
    }

    /** Mostra a lista oficial como ficou depois da importação, para conferência. */
    private fun verListaOficial() {
        if (oficial.isEmpty()) { toast("Este levantamento não tem lista oficial"); return }
        val tabela = repo.carregarBasePreparada(lev.id) ?: run {
            val comAlt = oficial.any { it.alternativo.isNotBlank() }
            listOf(listOf("Código", "Descrição", "Local") + (if (comAlt) listOf("Também aceita") else emptyList())) +
                    oficial.map { listOf(it.codigo, it.descricao, it.local) + (if (comAlt) listOf(it.alternativo) else emptyList()) }
        }
        val nCol = tabela[0].size
        val larguras = (0 until nCol).map { c -> tabela.maxOf { it.getOrElse(c) { "" }.length } }
        fun formatar(linha: List<String>) = (0 until nCol).joinToString("  ") { c ->
            val v = linha.getOrElse(c) { "" }
            if (c == nCol - 1) v else v.padEnd(larguras[c])
        }
        val titulos = formatar(tabela[0])
        val texto = android.text.SpannableStringBuilder()
        texto.append("${tabela.size - 1} itens")
        if (dataListaOficial.isNotBlank()) texto.append(" · importada em ${dataListaOficial.take(16)}")
        texto.append("\nArraste para o lado para ver a descrição completa.\n\n")
        val ini = texto.length
        texto.append(titulos)
        texto.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), ini, texto.length, 0)
        texto.append('\n').append("─".repeat(titulos.length.coerceAtMost(200))).append('\n')
        tabela.drop(1).forEach { texto.append(formatar(it)).append('\n') }
        val tv = TextView(this).apply {
            text = texto
            setTextIsSelectable(true)
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 11f
            setPadding(40, 24, 40, 24)
        }
        val rolagem = android.widget.ScrollView(this).apply {
            addView(android.widget.HorizontalScrollView(this@MainActivity).apply { addView(tv) })
        }
        dialogo()
            .setTitle("Lista oficial importada")
            .setView(rolagem)
            .setPositiveButton("Fechar", null)
            .show()
    }

    private fun removerLista() {
        if (oficial.isEmpty()) { toast("Este levantamento não tem lista oficial"); return }
        dialogo()
            .setTitle("Remover lista oficial?")
            .setMessage("A lista com ${oficial.size} itens será removida deste levantamento. As leituras são mantidas.")
            .setPositiveButton("Remover") { _, _ ->
                repo.removerLista(lev.id)
                oficial = emptyList()
                dataListaOficial = ""
                atualizarTela()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------- Compartilhar / exportar ----------------

    private fun escolherFormato(compartilhar: Boolean) {
        if (leituras.isEmpty() && oficial.isEmpty()) { toast("Nenhum item para exportar"); return }
        val formatos = if (compartilhar) Formato.values().toList() else Formato.values().filter { it != Formato.TEXTO }
        dialogo()
            .setTitle(if (compartilhar) "Compartilhar como…" else "Salvar cópia como…")
            .setItems(formatos.map { it.rotulo }.toTypedArray()) { _, i ->
                val f = formatos[i]
                val gerar = { ord: Ordenacao ->
                    try {
                        if (compartilhar) compartilhar(f, ord) else salvarCopia(f, ord)
                    } catch (e: Exception) {
                        erro("Não foi possível gerar o arquivo: ${e.message}")
                    }
                }
                if (f == Formato.PDF) escolherOrdenacao(gerar) else gerar(Ordenacao())
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Pergunta por qual coluna (e em que sentido) o PDF deve ser ordenado. */
    private fun escolherOrdenacao(continuar: (Ordenacao) -> Unit) {
        val campos = CampoOrdem.values()
        var c1 = campos.getOrElse(prefs.getInt("ord_campo1", 0)) { CampoOrdem.LEITURA }
        dialogo()
            .setTitle("Ordenar o PDF por:")
            .setSingleChoiceItems(campos.map { it.rotulo }.toTypedArray(), c1.ordinal) { _, i -> c1 = campos[i] }
            .setPositiveButton("Crescente ▲") { _, _ -> segundoCriterio(c1, false, continuar) }
            .setNegativeButton("Decrescente ▼") { _, _ -> segundoCriterio(c1, true, continuar) }
            .setNeutralButton("Cancelar", null)
            .show()
    }

    private fun segundoCriterio(c1: CampoOrdem, desc: Boolean, continuar: (Ordenacao) -> Unit) {
        prefs.edit().putInt("ord_campo1", c1.ordinal).putBoolean("ord_desc", desc).apply()
        if (c1 == CampoOrdem.LEITURA) {       // não há empates: dispensa o 2º critério
            continuar(Ordenacao(c1, desc, null))
            return
        }
        val opcoes = listOf<CampoOrdem?>(null) + CampoOrdem.values().filter { it != c1 && it != CampoOrdem.LEITURA }
        val rotulos = opcoes.map { it?.rotulo ?: "— Nenhum —" }.toTypedArray()
        var c2: CampoOrdem? = null
        dialogo()
            .setTitle("Depois ordenar por (opcional):")
            .setSingleChoiceItems(rotulos, 0) { _, i -> c2 = opcoes[i] }
            .setPositiveButton("Gerar PDF") { _, _ -> continuar(Ordenacao(c1, desc, c2)) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Local / Setor para o cabeçalho do PDF: o digitado na tela; se vazio, os locais das leituras. */
    private fun localDoRelatorio(): String {
        val digitado = editLocal.text.toString().trim().uppercase()
        if (digitado.isNotEmpty()) return digitado
        val locais = leituras.map { it.local.trim() }.filter { it.isNotEmpty() }.distinctBy { it.uppercase() }
        return when {
            locais.isEmpty() -> ""
            locais.size <= 3 -> locais.joinToString(", ")
            else -> locais.take(3).joinToString(", ") + " e outros"
        }
    }

    private fun gerarBytes(f: Formato, ord: Ordenacao = Ordenacao()): ByteArray = when (f) {
        Formato.XLSX -> Exportador.xlsx(lev.nome, comp, Repositorio.agora())
        Formato.CSV -> Exportador.csv(comp).toByteArray(Charsets.UTF_8)
        Formato.TEXTO -> Exportador.texto(lev.nome, comp).toByteArray(Charsets.UTF_8)
        Formato.PDF -> {
            val out = java.io.ByteArrayOutputStream()
            RelatorioPdf.gerar(lev.nome, comp, Repositorio.agora(), out, localDoRelatorio(), ord)
            out.toByteArray()
        }
    }

    private fun nomeArquivo(f: Formato): String {
        val semAcento = Normalizer.normalize(lev.nome, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val seguro = semAcento.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').take(40).ifEmpty { "levantamento" }
        val data = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "Patrimonio_${seguro}_$data.${f.ext}"
    }

    private fun compartilhar(f: Formato, ord: Ordenacao = Ordenacao()) {
        val assunto = "Levantamento de patrimônio – ${lev.nome}"
        if (f == Formato.TEXTO) {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, assunto)
                putExtra(Intent.EXTRA_TEXT, Exportador.texto(lev.nome, comp))
            }
            startActivity(Intent.createChooser(i, "Enviar por…"))
            return
        }
        val pasta = File(cacheDir, "exportar").apply { mkdirs() }
        pasta.listFiles()?.forEach { it.delete() }
        val arquivo = File(pasta, nomeArquivo(f))
        arquivo.writeBytes(gerarBytes(f, ord))
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", arquivo)
        val resumo = if (comp.temLista)
            "Lidos: ${comp.totalLidos} | Encontrados: ${comp.encontrados} de ${comp.totalOficial} | " +
                    "Faltando: ${comp.faltando.size} | Não cadastrados: ${comp.naoCadastrados}"
        else "Itens lidos: ${comp.totalLidos}"
        val i = Intent(Intent.ACTION_SEND).apply {
            type = f.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, assunto)
            putExtra(Intent.EXTRA_TEXT, "$assunto\n$resumo")
            clipData = ClipData.newRawUri(arquivo.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, "Enviar ${f.rotulo} por…"))
    }

    private fun salvarCopia(f: Formato, ord: Ordenacao = Ordenacao()) {
        bytesPendentes = gerarBytes(f, ord)
        val nome = nomeArquivo(f)
        when (f) {
            Formato.XLSX -> salvarXlsx.launch(nome)
            Formato.PDF -> salvarPdf.launch(nome)
            else -> salvarCsv.launch(nome)
        }
    }

    private fun gravarCopia(uri: Uri?) {
        val bytes = bytesPendentes
        bytesPendentes = null
        if (uri == null || bytes == null) return
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            toast("Cópia salva com sucesso")
        } catch (e: Exception) {
            erro("Erro ao salvar: ${e.message}")
        }
    }

    private fun verArquivo() {
        val f = repo.arquivoLeituras(lev.id)
        val conteudo = if (f.exists()) f.readText(Charsets.UTF_8).removePrefix(Csv.BOM) else "(nenhuma leitura)"
        val tv = TextView(this).apply {
            text = conteudo
            setTextIsSelectable(true)
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 12f
            setPadding(40, 24, 40, 24)
        }
        val rolagem = android.widget.ScrollView(this).apply {
            addView(android.widget.HorizontalScrollView(this@MainActivity).apply { addView(tv) })
        }
        dialogo()
            .setTitle("leituras.csv – ${lev.nome}")
            .setView(rolagem)
            .setPositiveButton("Fechar", null)
            .setNeutralButton("Compartilhar") { _, _ -> escolherFormato(compartilhar = true) }
            .show()
    }

    // ---------------- Menu ----------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_levantamentos -> abrirLevantamentos()
            R.id.menu_importar -> importarLista()
            R.id.menu_remover_lista -> removerLista()
            R.id.menu_ver_lista -> verListaOficial()
            R.id.menu_salvar_copia -> escolherFormato(compartilhar = false)
            R.id.menu_ver_arquivo -> verArquivo()
            R.id.menu_limpar -> limparLeituras()
            R.id.menu_ajuda -> mostrarAjuda()
            R.id.menu_sobre -> dialogo()
                .setTitle("Onde ficam os arquivos")
                .setMessage("Cada levantamento fica em uma pasta própria:\n\n" +
                        "${File(repo.pasta, lev.id).absolutePath}\n\n" +
                        "• leituras.csv – etiquetas lidas\n• lista_oficial.csv – lista importada\n\n" +
                        "No Android 11 ou superior essa pasta é protegida. Para ter o arquivo em Downloads, " +
                        "use o menu \"Salvar cópia em…\".")
                .setPositiveButton("OK", null)
                .show()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun mostrarAjuda() {
        dialogo()
            .setTitle("Como usar o PatCode")
            .setMessage(
                "1. LEVANTAMENTO – toque em \"Trocar\" e crie um levantamento para cada inventário " +
                        "(ex.: \"Prédio A – 2026\").\n\n" +
                        "2. LISTA OFICIAL – logo depois de criar o levantamento e ANTES de escanear, " +
                        "toque em \"Importar lista oficial\" e escolha a planilha (.xlsx) ou .csv. " +
                        "A planilha de patrimônio (Divisão, Seção, Tombamento, Descrição) é limpa e importada sozinha, " +
                        "mesmo com o cabeçalho da PCDF; no fim, toque em VER DADOS IMPORTADOS para conferir. " +
                        "Com outros títulos, indique as colunas.\n\n" +
                        "3. LOCAL – digite a sala/setor onde você está. Ele é gravado em cada leitura.\n\n" +
                        "4. ESCANEAR – toque no botão 📷 (ao lado de Lanterna) e leia as etiquetas. O app avisa se o item não consta na lista.\n\n" +
                        "5. CONFERIR – use os filtros Encontrados, Faltando e Não cadastrados, " +
                        "a busca e o filtro por local.\n\n" +
                        "6. COMPARTILHAR – envie em Excel, PDF, CSV ou texto por e-mail ou WhatsApp."
            )
            .setPositiveButton("Entendi", null)
            .show()
    }

    // ---------------- Utilidades ----------------

    private fun dialogo() = MaterialAlertDialogBuilder(this)

    private fun comMargem(v: View): View = FrameLayout(this).apply {
        val m = (20 * resources.displayMetrics.density).toInt()
        setPadding(m, m / 2, m, 0)
        addView(v)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    /** Mensagem da leitura no TOPO da tela (aparece também por cima da câmera na leitura contínua). */
    private fun avisoTopo(msg: String) {
        val d = resources.displayMetrics.density
        val texto = TextView(this).apply {
            text = msg
            setTextColor(android.graphics.Color.WHITE)
            textSize = 15f
            setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24 * d
                setColor(android.graphics.Color.argb(235, 50, 50, 50))
            }
        }
        @Suppress("DEPRECATION")
        Toast(applicationContext).apply {
            duration = Toast.LENGTH_SHORT
            view = texto
            setGravity(android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL, 0, (64 * d).toInt())
        }.show()
    }

    private fun erro(msg: String) {
        dialogo().setTitle("Atenção").setMessage(msg).setPositiveButton("OK", null).show()
    }
}
