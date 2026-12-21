# PatCode 2.0 – Leitor e conferência de patrimônio (Android)

App Android que lê o código de barras das etiquetas de patrimônio e confere com a lista oficial. Ele mostra o que foi encontrado, o que está faltando e o que não está cadastrado. Os relatórios saem em Excel, PDF, CSV ou texto e podem ser enviados por e-mail ou WhatsApp.

## Novidades da versão 2.11

- **Fim das leituras falsas:** a câmera agora lê só códigos **Code 128**, o formato das etiquetas de patrimônio. Leituras que não sejam só números (com ou sem pontos) são descartadas, aparece "Leitura inválida ignorada" no topo e a câmera reabre. Códigos digitados à mão não passam por esse filtro.

## Novidades da versão 2.10

- **Mensagem da leitura no topo da tela:** o aviso que aparece após cada leitura (encontrado, não consta na lista, já lido) agora surge no alto da tela, e não mais embaixo.
- **Quadro da lista oficial mais limpo:** mostra só "Lista oficial: N itens – importada em …". Os totais ficam nos botões de filtro.
- **Percentuais nos botões:** `Lidos: x (x%)`, `Encontrados: x (x%)`, `Faltando: x (x%)` e `Não cadastrados: x (x%)`. Lidos, Encontrados e Faltando são calculados sobre o total da lista oficial; Não cadastrados, sobre os itens lidos.

## Novidades da versão 2.9

- **Divisão/Seção nos relatórios:** Excel, PDF, CSV e texto agora trazem a coluna **Divisão/Seção** da lista oficial, ao lado do **Local** digitado na leitura. O PDF também pode ser ordenado por Divisão/Seção.

## Novidades da versão 2.8

- **Botão de escanear menor:** agora mostra só o ícone 📷 e fica logo após "Lanterna".
- **Local de cada item lido:** abaixo do item encontrado, depois da data e hora, aparece **Divisão/Seção** da lista oficial (ex.: `DGI/SGTIC`). Para itens não cadastrados, continua aparecendo o local digitado. O local digitado segue gravado na leitura e nos relatórios. Ao tocar no item, os dois aparecem.
- Listas importadas antes da 2.8: use **Reimportar lista oficial** uma vez para aparecer Divisão/Seção.

## Novidades da versão 2.7

- **Limpeza automática da planilha:** ao importar a lista oficial, o app aceita a planilha da PCDF do jeito que ela vem, sem tratar antes, e faz sozinho:
  1. remove o cabeçalho (títulos do órgão e linha de títulos), o rodapé, os totais e a assinatura;
  2. usa só as colunas A a D: Divisão, Seção, Tombamento e Descrição;
  3. deixa só números no Tombamento (`00200.184.684` → `00200184684`);
  4. cria **Orgão**, com os dígitos à esquerda dos 6 últimos (`00200`), e **Patrimônio**, com os 6 últimos dígitos (`184684`).
- **Colunas identificadas sozinhas:** o usuário não escolhe nada.
- **Confirmação:** ao final, aparece a mensagem "Importação concluída com sucesso" com as linhas lidas, o cabeçalho removido, os itens importados e os órgãos encontrados. Linhas sem tombamento e tombamentos repetidos são apontados.
- **Botão VER DADOS IMPORTADOS:** mostra a base como ficou (Divisão, Seção, Tombamento, Orgão, Patrimônio, Descrição), para conferir com a planilha. O mesmo vale para **⋮ → Ver lista oficial importada**.

## Novidades da versão 2.6

- **Importação automática:** se a 1ª linha da planilha tiver os títulos **Patrimônio**, **Tombamento**, **Descrição** e **Seção**, o app reconhece as colunas e importa sem perguntar nada. A ordem não importa. No resumo final, o botão **Trocar colunas** permite escolher à mão.
- **Aceita os dois números:** a etiqueta pode trazer só o patrimônio (`003982`) ou o tombamento completo (`05100003982` ou `05100.003.982`). O app reconhece que é o mesmo bem.

## Novidade da versão 2.5

- **Atualização por cima sem perder dados:** todo APK agora é assinado com a mesma chave (`app/patcode.p12`). Na passagem para a 2.5 ainda é preciso desinstalar a versão antiga uma última vez. Da 2.5 em diante, basta instalar por cima.

## Novidades da versão 2.0

- **Vários levantamentos:** um para cada inventário (ex.: "Prédio A – 2026"). Você pode criar, abrir, renomear e excluir.
- **Conferência com a lista oficial:** importe a planilha oficial (.xlsx ou .csv). A cada leitura, o app avisa se o item consta na lista e mostra a descrição do bem.
- **Filtros:** Lidos, Encontrados, Faltando e Não cadastrados, com contadores e barra de progresso. Há também busca por código ou descrição e filtro por local.
- **Exportar em Excel (.xlsx) e PDF:** além de CSV e texto. O Excel vem com as abas Resumo, Lidos, Faltando e Não cadastrados.
- **Marcar como encontrado:** toque em um item "Faltando" para registrá-lo à mão.
- **Botão 🗑 Limpar Leituras:** apaga uma leitura escolhida ou todas as leituras do levantamento, sempre pedindo confirmação antes. A lista oficial é mantida.
- **Novo visual:** cabeçalho e botões dourados com letras pretas.
- Os dados da versão 1.0 são migrados automaticamente para o levantamento "Levantamento inicial".

---

## Quando importar a lista oficial

**Logo depois de criar o levantamento e antes de começar a escanear.**

1. Toque em **Trocar** e depois em **＋ NOVO LEVANTAMENTO**. Dê um nome, por exemplo "Prédio A – 2026".
2. O app pergunta se você quer importar a lista oficial. Toque em **Importar lista**.
3. Escolha o arquivo no celular (.xlsx ou .csv). Para isso, ele precisa estar no celular: baixe do e-mail ou WhatsApp, ou salve do Google Drive.
4. A planilha de patrimônio (com a coluna **Tombamento**) é limpa e importada na hora, mesmo com o cabeçalho da PCDF. Confira o resultado em **VER DADOS IMPORTADOS**. Com outros títulos, indique as colunas em 3 passos. O app já sugere as colunas automaticamente:
   1. Coluna do **nº de patrimônio** (obrigatória)
   2. Coluna da **descrição do bem** (opcional)
   3. Coluna do **local/setor** (opcional)
5. Pronto. Agora é só escanear. O quadro da lista mostra "Lista oficial: N itens – importada em dd/mm/aaaa hh:mm".

**Reimportar (trocar a lista):** depois da primeira importação, o botão passa a se chamar **🔄 Reimportar lista oficial**. O app mostra uma tela de confirmação avisando que o arquivo antigo será apagado. Ele só é apagado depois que o novo arquivo for lido e as colunas forem definidas; se você cancelar no meio, nada muda. As leituras são mantidas e conferidas com a nova lista. Dá para reimportar quantas vezes precisar.

Você também pode importar depois, pelo botão **Importar lista oficial** ou pelo menu **⋮**. As leituras já feitas são conferidas na hora.

### Como deve estar a planilha
- A planilha **pode ou não ter uma linha de títulos**. Ao importar, o app mostra a 1ª linha e pergunta se ela é **TÍTULO** (não é importada) ou **ITEM** (é importada). Ele já sugere a resposta.
- No final aparece um resumo para conferir com o Excel: linhas no arquivo, itens importados, linhas sem código e códigos repetidos.
- Uma linha por bem.
- Se for Excel, o app usa a **primeira aba**.
- Excel antigo (.xls) não é aceito. Abra no Excel e use **Salvar como → Pasta de Trabalho do Excel (.xlsx)**.
- Zeros à esquerda não atrapalham: `001234` e `1234` são considerados o mesmo patrimônio.

---

## Uso no dia a dia

1. Digite o **Local / Setor** onde você está (ex.: "SALA 12"). O texto fica sempre em maiúsculas.
2. Toque no botão **📷** (ao lado de "Lanterna"). Com **Leitura contínua** ligada, a câmera reabre sozinha após cada leitura.
3. Se o item lido **não constar na lista oficial**, o app avisa com 3 bipes, 1 segundo de pausa e mais 3 bipes. O som segue o volume de mídia do celular.
4. Acompanhe os contadores **Encontrados / Faltando / Não cadastrados**.
5. No fim, toque em **Compartilhar**, escolha **Excel**, **PDF**, **CSV** ou **Texto** e depois o WhatsApp, Gmail, Outlook etc. No **PDF**, o app pergunta a ordenação: a coluna principal (Ordem de leitura, Código, Descrição, Local / Setor, Situação, Data/hora ou Divisão/Seção), o sentido (crescente ▲ ou decrescente ▼) e, se quiser, uma segunda coluna de desempate. O cabeçalho do PDF mostra o Local / Setor digitado e a ordenação usada.

---

## Como atualizar o app no GitHub

1. Descompacte o zip. Vai aparecer a pasta `PatCode`.
2. No repositório do GitHub, clique em **Add file → Upload files**.
3. Abra a pasta `PatCode` e arraste **as pastas e arquivos de dentro dela**: `app`, `gradle`, `README.md`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew` e `gradlew.bat`.
4. Clique em **Commit changes**. Os arquivos com o mesmo nome são substituídos.
5. Abra a aba **Actions** e espere o "Gerar APK" ficar verde (cerca de 5 minutos).
6. No celular, abra **Releases** e baixe o novo `PatCode.apk` (versão v2.0.x).
7. Instale **por cima** da versão atual. **Não desinstale antes**, senão os dados são apagados.

**Só na passagem para a 2.5:** o Android vai recusar a instalação por cima, porque as versões antigas tinham outra assinatura. Em cada levantamento, use **⋮ → Salvar cópia em…** (Excel e CSV) e guarde os arquivos em Downloads ou no Drive. Só depois desinstale a versão antiga e instale a 2.5.

**Arquivo `app/patcode.p12`:** é a chave de assinatura. Não apague, não troque e guarde uma cópia. Sem ela, volta a ser preciso desinstalar para atualizar. Prefira manter o repositório privado: quem tiver a chave consegue gerar um APK que o celular aceita como atualização do PatCode.

O arquivo `.github/workflows/build-apk.yml` não precisa ser trocado. A versão nova só muda o nome da release de v1.0.x para v2.0.x.

## Como instalar no celular sem a Play Store

1. Abra o `PatCode.apk` baixado.
2. Se aparecer o bloqueio, toque em **Configurações → Permitir desta fonte** e volte.
3. Toque em **Instalar** (ou em **Atualizar**). Se o Play Protect avisar, toque em **Mais detalhes → Instalar mesmo assim**.

Requisito: Android 7.0 ou superior.

---

## Onde ficam os arquivos no celular

`Android/data/br.patcode.app/files/levantamentos/<id>/`
- `leituras.csv`: etiquetas lidas
- `lista_oficial.csv`: lista importada
- `info.txt`: nome do levantamento

No Android 11 ou superior essa pasta é protegida. Para ter uma cópia em Downloads, use **⋮ → Salvar cópia em…**.

## Estrutura do código

```
app/src/main/java/br/patcode/app/
  MainActivity.kt            tela principal: leitura, filtros, importação, compartilhamento
  LevantamentosActivity.kt   criar/abrir/renomear/excluir levantamentos
  Repositorio.kt             armazenamento, CSV e comparação com a lista oficial
  ImportadorLista.kt         leitura de .xlsx e .csv
  Ordenacao.kt               ordenação do relatório PDF
  Exportador.kt              geração de Excel (.xlsx), CSV e texto
  RelatorioPdf.kt            geração do relatório PDF
  ItensAdapter.kt            lista de itens
  CaptureActivityPortrait.kt câmera em modo retrato
```

O app não tem permissão de internet. Ele pede apenas a câmera.
