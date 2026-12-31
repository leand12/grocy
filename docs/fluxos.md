# Fluxos dos clientes

Os percursos que decidem a app, no Android e na web, com as decisões e o porquê de cada uma. Os ecrãs vêm depois, a partir dos protótipos. Aqui fica o que acontece em cada passo e as regras que os clientes seguem.
As regras do servidor estão nos outros docs, e este só as refere.

## Percursos

| # | Percurso | Onde | Porque decide |
|---|---|---|---|
| 1 | [Na loja, sem rede](#1-na-loja-sem-rede) | Android | É a única parte offline, e usa-se com pressa e numa só mão |
| 2 | [Chegar a casa e arrumar](#2-chegar-a-casa-e-arrumar) | Android | É o que mantém o stock certo. Se for chato, ninguém o faz, e o resto da app deixa de servir |
| 3 | [Ler um código](#3-ler-um-código) | Android | É por aqui que entram os produtos. Decide se o catálogo cresce depressa |
| 4 | [Gastar no dia a dia](#4-gastar-no-dia-a-dia) | os dois | Decide o ecrã inicial |
| 5 | [Cozinhar uma receita](#5-cozinhar-uma-receita) | os dois | Junta as receitas, o stock e o desfazer |
| 6 | [Planear a semana e encher a lista](#6-planear-a-semana-e-encher-a-lista) | sobretudo web | Liga o plano ao "o que falta" |
| 7 | [Primeira utilização](#7-primeira-utilização) | os dois | Decide como a app se liga a uma casa |

## Navegação

- **Ecrã estreito** (o telemóvel, ou a web num telemóvel): uma barra em baixo com Hoje, Despensa, Lista, Plano e Receitas, e o botão para ler códigos sempre à vista. Na web, que não tem câmara, o botão abre só o campo onde se escreve o código.
- **Ecrã largo** (a web num computador, ou um tablet): os mesmos cinco destinos numa barra lateral, mais Histórico, Catálogo (produtos, unidades, categorias, lojas, refeições do dia e categorias das receitas) e Definições. No topo da barra fica o campo onde se escreve o código. Serve também para um leitor USB, que escreve como um teclado e acaba com Enter.
- **Largura de leitura:** num ecrã largo, as listas e os formulários ficam ao centro, com 720 dp no máximo, porque linhas mais compridas leem-se mal. Com espaço para duas colunas, a Despensa abre a ficha do produto ao lado da lista, que fica onde estava.
- **O botão de ler não tapa nada:** as listas com ele deixam espaço livre no fim, para o último item subir acima do botão.
- **Num ecrã estreito,** o histórico, o catálogo e as definições ficam no menu do topo (⋮), com os mesmos ícones da barra lateral. Com a barra lateral, esse menu desaparece.
- **Os menus** são todos iguais (`AppMenu`): com 200 dp de largura no mínimo, os cantos redondos das folhas e um ícone (ou a imagem do produto) à esquerda de cada opção. A opção escolhida tem o fundo de escolhida e, se não tiver um valor à direita, o visto. O menu do Material encolhia até à opção mais comprida, e com palavras curtas ("Histórico") ficava uma tira estreita, difícil de acertar com o dedo.
- **Botões só com ícone** mostram o nome da ação ao passar o rato ou com um toque prolongado.
- **Adicionar fica no topo,** com o "+" à direita do título, em todos os ecrãs: as receitas, o catálogo, as rotações. Os botões do topo são só ícones, como "Reordenar" no catálogo. A exceção é o "Guardar" dos formulários e do modo Reordenar, que guarda como um formulário.
  - **Porquê:** nos separadores, o canto de baixo é do botão de ler, sempre à vista no telemóvel. Com um botão flutuante para adicionar nos ecrãs que não o têm, o mesmo gesto ficava em sítios diferentes de ecrã para ecrã.
- **Um ecrã sem nada** mostra o ícone, o título, o texto e, se houver, a ação (`EmptyState`): "A despensa está vazia", "Ainda não há listas", "Ainda não há refeições do dia". **Uma parte de um ecrã sem nada,** ou uma nota sobre ela, vai num cartão cinzento, com o ícone à esquerda (`InfoNote`): "Nada planeado para hoje.", ou um separador vazio no catálogo. "Tentar outra vez" fica à direita do texto, dentro do cartão.
- **Pela largura, e não pela plataforma:** um tablet Android tem a barra lateral, e a web num telemóvel tem a barra em baixo. O catálogo é o mesmo nos dois.
- **Os separadores guardam onde se estava:** voltar a um separador repõe o ecrã em que se estava nele. Tocar no separador onde já se está volta ao início dele (de uma receita aberta, à lista das receitas). Um ecrã interior (uma receita, a rotação) deixa marcado o separador a que pertence.

## Regras comuns

- **Desfazer:** a resposta de cada operação de stock traz o batch, por isso a app mostra sempre "Desfazer" logo a seguir. Para mais tarde, há o histórico (ver [Desfazer](stock.md#desfazer)).
- **Sem confirmações:** arrumar, gastar e cozinhar fazem-se com um toque. O ecrã já mostra o que vai acontecer, e o desfazer faz as vezes da confirmação.
- **O que não se desfaz pergunta antes:** apagar uma receita perde as instruções e os ingredientes, por isso pede confirmação e lembra que arquivar a esconde sem perder nada.
- **Sair com alterações por guardar** pergunta "Descartar alterações?", pela mesma razão: o que se escreveu e não se guardou não se recupera.
- **Guardar um formulário** (um produto, uma receita, uma rotação, uma categoria):
  - "Guardar" só fica ativo quando há alterações, e enquanto o pedido corre mostra que está a guardar. Depois de guardar, desliga-se outra vez, e é isso que confirma que não ficou nada por guardar;
  - guardar uma edição volta ao ecrã de onde se veio, com "«Arroz» guardado" num aviso em baixo. Um aviso no próprio formulário passava despercebido, sobretudo num formulário comprido;
  - criar um produto é a exceção: fica no formulário, porque o passo seguinte é juntar os códigos e as conversões. O aviso diz "«Arroz» criado. Junta agora os códigos e as conversões.", e o ecrã desce até eles. Uma receita nova abre-se no lugar do formulário;
  - o que se grava à parte do "Guardar" (um código, uma conversão, uma imagem) fecha o painel quando acaba de gravar e mostra o mesmo aviso.
- **Esperar pela rede:**
  - **O que é local não mostra espera.** No telemóvel, a lista de compras grava-se no telemóvel e envia-se depois, e o "por enviar" já diz o que falta. A navegação, os filtros e as escolhas dentro de um painel também não esperam por nada.
  - **O que espera pela rede mostra a espera onde se tocou.** Num botão, a roda fica por cima do texto, que continua lá invisível, por isso o botão não muda de largura nem empurra o que está ao lado. Numa linha, a roda fica no lugar do ícone, ou da imagem; numa linha sem ícone, no lugar do que está à direita. Numa imagem de um formulário, por cima dela. No botão de ler e no campo do código, enquanto o servidor procura o código lido.
  - **Só onde se tocou.** Num ecrã com vários botões que mandam pedidos (os da ficha, os de cada alerta do "Hoje", "Arquivar" e "Apagar"), a roda fica só no que se tocou. Enquanto o pedido corre, o que podia mandar outro fica desligado.
  - **Um painel ou uma pergunta que manda um pedido fica aberto até ele acabar,** com a roda no botão ou na linha, e depois fecha, com o aviso do ecrã por baixo. Antes, fechava logo: o ecrã por baixo ficava com os botões desligados, sem nada a dizer porquê, durante os segundos do pedido. Isto vale para os painéis do stock (acertar, gastar outra quantidade, abrir, comprar, mudar de sítio, as escolhas do lote e da embalagem, o painel do lote), para os do catálogo e do formulário do produto, para as escolhas do plano e da rotação, e para as perguntas de apagar, desativar uma pessoa ou terminar uma sessão.
- **Criar onde se escolhe:** onde se escolhe um produto, uma categoria ou a loja de um lote, e o que se procura não existe, cria-se ali, já com o texto escrito, sem sair do que se estava a fazer. O que se criou fica escolhido. Precisa de rede, como tudo o que muda o catálogo.
- O sítio influencia o lembrete de frescura. A data impressa só muda ao corrigir o rótulo.
- **A data do rótulo e o lembrete da casa nunca partilham a linha:** "Data do rótulo" mostra só o que vem impresso, e "Lembrete da casa" mostra o dia do lembrete, só para ler. A primeira versão escrevia "Rever em 22 jan (estimativa)" na linha do rótulo de umas maçãs, que não têm rótulo.
- **O diálogo do rótulo** pergunta o que diz o rótulo, nas frases impressas ("Consumir até …", "Consumir de preferência antes de …", "Não sei qual é"), numa lista com um círculo cada, e a data, escrita ou no calendário. Três chips partiam-se em duas linhas num telemóvel.
- **A hora de abertura escolhe-se:** no calendário e depois no relógio, sem passar de agora, e só quando há um prazo em horas para contar. Com um lembrete em dias depois de aberto, pede-se só o dia, e a linha diz para quê ("Para o lembrete da casa, 3 dias depois"); sem nenhum dos dois, nada. Escrever "DD/MM/AAAA HH:MM" pedia um formato que ninguém sabe de cor. A data do rótulo continua a escrever-se (com o calendário ao lado), porque pode vir só com o mês ou o ano.
- **Um prazo do rótulo escreve-se em horas ou em dias:** um campo para o número, com a unidade como sufixo, e por baixo "horas" ou "dias", porque os rótulos dizem as duas coisas ("24 horas", "3 dias"). Ao lado do número, os chips apertavam o nome do prazo em duas linhas. Guarda-se sempre em horas; com dias, o campo diz quanto dá ("3 dias = 72 h"), para 24 escrito em dias não passar por 24 horas. Mostra-se em dias quando dá dias certos ("dura 3 dias").
- **Um preço escreve-se pela embalagem ou por kg:** o campo leva como sufixo o que se escreve ("€" ou "€/kg"). Por baixo ficam os chips "Por embalagem" (sem embalagem, "Pelo lote") e "Por kg", "Por litro" ou "Por unidade", porque as etiquetas dizem as duas coisas ("1,99 €" e "2,65 €/kg"), e a fruta a granel só tem o preço por kg. Mudar de chip lê o mesmo número no outro, como nas horas e nos dias: escreve-se o que está na etiqueta e diz-se o que é, por qualquer ordem. Converter o número ao mudar de chip estragava isso. O campo diz por baixo quanto dá no outro ("1,99 € por 750 g = 2,65 €/kg"), o que também serve para comparar embalagens. Guarda-se como se escreveu (ver [Preços](stock.md#preços)). Por presença não há quantidade, e numa embalagem de 1 kg, 1 L ou 1 un os dois dão o mesmo: aí não há chips. Os preços mostram-se sempre com os cêntimos ("1,90 €", e não "1,9 €").
- **O prazo do rótulo não herda o lembrete da casa:** o lembrete é uma estimativa da casa ("Ainda está bom?"), e o prazo é o que a embalagem diz, um limite. Por isso o campo do lote fica vazio sem prazo, e por cima diz o que vale: "O que a embalagem diz. Sem prazo, vale o lembrete da casa: 3 dias depois de aberto." Com os 3 dias do fiambre na ficha e o campo vazio no lote, parecia que faltava herdar.
- **O telemóvel sem rede:**
  - a lista de compras funciona toda (ver [Offline](arquitetura.md#offline));
  - o stock vê-se, porque os lotes estão guardados no telemóvel, mas as ações ficam desligadas;
  - as receitas e o plano dizem "Precisa de rede" e não ficam em cache.
- **Os detalhes de uma linha:** cada um tem a sua forma, para se ler de relance. Cinco coisas de tipos diferentes juntas com "·" liam-se como uma frase só, e nada sobressaía.
  - **O título** é a quantidade. Na ficha, os lotes agrupam-se pelo que se vê na mão, e o título de um grupo é a embalagem (ver [Ler um código](#3-ler-um-código)).
  - **A validade** vai à direita, numa etiqueta, que muda de cor perto do fim do prazo.
  - **O resto** fica por baixo, separado pelo espaço e com o ícone do que é: o cadeado aberto, o sítio, a etiqueta da embalagem, a loja, o euro do preço e, numa família, a variedade, com a seta que desce e vira (↳), a mesma linha que liga o pai às variedades na Despensa. O que não cabe passa para a linha seguinte (`Details`). A variedade levava uma folha, que se confundia com a do ambiente.
  - **As datas:** uma validade é uma ampulheta que se vai esvaziando. Cheia em cima, a esvaziar e a amarelo quando está a acabar, e vazia e a vermelho quando passou, também nos títulos do "Hoje". Assim o ícone diz o mesmo que a cor. A data de compra leva o calendário com o dia marcado, porque não conta para trás.
    - **A etiqueta tem só a data** (`StockDueTag`), seja do rótulo, de um lembrete da casa ou de uma instrução: o que ela quer dizer lê-se no lote. Só o vermelho é de um limite. Um lembrete ou uma preferência que passaram ficam a amarelo. Um rótulo ao mês ou ao ano mostra-se como vem ("abr 2027"), sem inventar o dia, e uma instrução em horas mostra a hora ("hoje, 18:00"). Um lote com uma condição por confirmar diz "Verificar", com o ícone do aviso em vez da ampulheta, porque não tem uma data que conte.
    - **Porquê:** a conservação trouxe vários tipos de data, e a primeira versão escrevia-os por extenso no lugar da etiqueta ("De preferência · 04/2027", "Rever · 23 mar 2027"). Cada linha da Despensa ficava com uma largura diferente, e o nome do produto encolhia.
  - **O sítio diz o frio:** um lote está na Despensa, no Frigorífico ou no Congelador, os três sítios que todas as casas têm; dois frigoríficos são o mesmo sítio (ver [Armazenamento](modelo-de-dados.md#armazenamento)). Nos perfis, que dizem como se guarda o produto, os mesmos três chamam-se Ambiente, Refrigerado e Congelado. Têm ícones do Material Symbols: a folha (`nest_eco_leaf`) para a Despensa, o ar frio (`air`) para o Frigorífico e o floco de neve (`mode_cool`) para o Congelador. Usam-se em todo o lado: nos lotes, no "Hoje", no "O que entrou" e onde se escolhe o sítio. Um lote não diz "congelado", porque o sítio já o diz. O que há aberto num produto mostra-se com o cadeado ao lado da quantidade ("🔓 320 g"). O congelado não se mostra à parte, nem na Despensa nem no cabeçalho da ficha: soma-se ao total, e o frio vê-se nas secções por sítio da ficha (ver [Gastar no dia a dia](#4-gastar-no-dia-a-dia)).
  - **Porque esses ícones:** cada um diz o estado do que lá está: a folha, o que fica à temperatura da casa; o ar, o frio do frigorífico; o floco, o congelado. São do Material Symbols (Apache 2.0), como os outros ícones da app, e leem-se a 16 dp. Antes eram um disco cheio com o desenho recortado por dentro (duas linhas, o ar e o floco) e, antes disso, a casa, o termómetro e o floco. Ficam de fora o sol (lê-se como "calor" ou "tempo"), o termómetro (lê-se como "temperatura", e não como frio) e o frigorífico (é o ícone da Despensa).
  - **Uma família é uma ficha só:** escolhe-se o pai ("Todas") ou uma variedade no título da ficha (ver [Ler um código](#3-ler-um-código)).
  - **O nome de uma variedade leva o da família:** sozinha, "Natural" não diz de quê. Nas linhas, nos títulos e onde se escolhe um produto, o nome da família vem antes, a cinzento, como no título da ficha: "Iogurte › Natural" (`ProductName`). A meio de uma frase (o histórico, os avisos, o título de um painel), juntam-se: "1 un de iogurte natural". As listas ordenam-se pelo nome todo, e procurar "iogurte" na lista de compras, ou onde se escolhe um produto, mostra também as variedades. Escrever o nome exato de um produto conta com o nome todo: "Licor café" é a variedade, e "Café" o produto simples. Ficam de fora a Despensa e o catálogo, onde a árvore já diz a família, e a ficha, que a tem no título. É sempre assim, mesmo que a variedade repita o nome do pai: o nome de uma variedade é só o que a distingue (ver [Variedades](modelo-de-dados.md#variedades)), e o campo do nome mostra a família antes ("Iogurte › [Natural]").
  - **O "·" fica para o que é uma coisa só:** a marca e a descrição de uma embalagem ("Congelados · picada"), ou o nome e o conteúdo ("Super Bock · 20 cl").
  - **As palavras da conservação:** "lembrete" para o que a casa calcula (nunca "aviso" nem "revisão"); "prazo" para os limites, do rótulo ou em horas; "sítio" para onde está (nunca "local"), como em "Mudar de sítio"; "depois de", e não "após". As datas do rótulo dizem-se como vêm impressas: "Consumir até 21 dez", "Consumir de preferência antes de 25 dez" e, só com o mês ou o ano, "antes do fim de abr 2027". Os erros dizem o que fazer, na voz da app: "Não percebi a data. Escreve-a como DD/MM/AAAA."
  - **O nome de uma embalagem numa lista** só tem o que for preciso para a distinguir das outras: a marca e a descrição; se outra ficar com o mesmo nome, também o conteúdo ("Super Bock · 330 ml"); se ainda assim, o fim do código. Duas linhas da mesma embalagem em sítios diferentes distinguem-se pelo sítio.
- **Quantidades:** aparecem na unidade de visualização do produto. Quando ela é a base da massa ou do volume, é automática: g ou ml até 1000, e kg ou L daí para cima, com duas casas decimais (uma a partir de 10), por isso 10 801 g lê-se "10,8 kg". Os lotes num congelador mostram-se na unidade base (g ou kg, ml ou L), porque o que se congela vai quase sempre ao peso. Fora do congelador, voltam à unidade de visualização. As ações rápidas contam unidades ou embalagens (ver [Gastar no dia a dia](#4-gastar-no-dia-a-dia)). Para uma quantidade exata, escreve-se o número e escolhe-se a unidade. Só aparecem as unidades que convertem para o produto.
- **Em embalagens:** na Despensa, na ficha e nos grupos de "Gastar" e "Abrir", o stock de um produto na unidade automática conta-se em embalagens, uma linha por tamanho, as maiores primeiro:
  - **cada linha** tem as fechadas desse tamanho e, com o cadeado, o que há aberto: "2 × 1 kg 🔓 320 g". Uma embalagem a que falta parte está sempre aberta, porque o servidor abre o resto (ver [Lotes abertos](stock.md#lotes-abertos)). As abertas do mesmo tamanho somam-se, por isso "🔓 320 g" não diz quantas são;
  - **o tamanho é o conteúdo do código do lote,** e mais nada: duas marcas de 1 L, de lojas diferentes, uma no frigorífico e outra na despensa, ou de variedades diferentes num pai, ficam na mesma linha. O congelado também, porque na unidade automática já está na unidade base;
  - **os lotes sem código** juntam-se numa última linha, com o que há fechado e, com o cadeado, o que há aberto: "1,2 kg 🔓 300 g". Num produto sem códigos é a única linha, e é o total;
  - **as colunas alinham-se:** o número de fechadas à direita, depois o conteúdo e depois o aberto. Num tamanho só com abertas, a linha tem só o aberto;
  - **o total vem primeiro:** na Despensa, por baixo do nome, com as embalagens à direita dele, mais pequenas e a cinzento; a coluna do total tem uma largura mínima, para as embalagens começarem no mesmo sítio em quase todas as linhas. Se não couberem ao lado, passam para baixo do total. Na ficha, o total é grande, com o da família e o mínimo na mesma linha, e as embalagens vão por baixo, a cinzento. Quando as embalagens são uma quantidade só, que é o total ("2,4 kg", "🔓 210 ml"), fica só ela;
  - **nas contagens à unidade não,** porque "8 un" lê-se melhor do que "2 × 4 un", nem com outra unidade de visualização escolhida (a cebola em unidades). Aí fica o total, com o congelado somado, na unidade de visualização ("4,667 un"), e o aberto com o cadeado.

**Decisões:**
- **O total primeiro, e as embalagens ao lado:** o total é a primeira coisa que se quer saber, e as embalagens dizem como ele está na prateleira; as duas importam. Antes, o total ia à direita, a cinzento, por baixo da validade, e era preciso procurá-lo. Com as embalagens por baixo do total, cada linha crescia uma linha; ao lado, a Despensa fica com a mesma altura.
- **Uma linha por tamanho, com o aberto somado:** antes era tudo numa linha ("8 × 330 ml + 6 × 200 ml + 500 g"), com o aberto misturado no resto. Mostrar cada aberta à parte ("153 g + 47 g") dizia quantas há, mas raramente há mais do que uma, e as linhas ficavam compridas. O cadeado diz que é aberto, coisa que o "+" não dizia.
- **Um lote sem código fica à parte:** contava em embalagens do código preferido, que podiam não ser as da prateleira (a carne picada congelada em sacos de 400 g, com o preferido de 500 g).
- **Sem um botão para trocar entre as embalagens e o total:** os dois cabem na mesma linha. Deslizar a linha para o lado não se descobre e choca com o gesto de voltar atrás, e um botão para a lista toda é um modo de que nos esquecemos.

## 1. Na loja, sem rede

1. Abre-se a lista da loja onde se está. Os itens aparecem agrupados pela categoria raiz, pela ordem das categorias. Por exemplo, a maçã e a batata ficam juntas em «Fruta e legumes».
2. Um toque risca o item, e ele desce para "No carrinho".
3. Também se pode ler o código da embalagem. A app procura-o no telemóvel e risca o item desse produto, guardando a marca lida:
   - se o item estiver noutra lista, passa para esta, porque o lote fica com a loja da lista;
   - se o código for de uma variedade e a lista tiver o pai ("Batata"), risca esse item e passa-o para a variedade;
   - se o produto não estiver em lista nenhuma, é acrescentado já riscado.
4. Para acrescentar um item, escreve-se o nome. A app sugere produtos e, no fim, "Acrescentar «…» como texto", que acrescenta sempre texto livre, mesmo que haja um produto com esse nome. O Enter é um atalho: acrescenta o produto com exatamente esse nome, sem distinguir maiúsculas, e, se não houver, texto livre. Sem quantidade, o item conta como uma embalagem, e a lista diz qual: a marca e o conteúdo do código lido ou do preferido ("1 embalagem · Mimosa 1 L"). Um item em texto livre tem um ícone de nota e o atalho "Associar a um produto", que procura pelas palavras do texto e funciona sem rede. Associar não é obrigatório: ao arrumar, o texto livre sai da lista sem entrar no stock (percurso 2).
5. "Não há aqui" passa o item para outra lista.
6. Em baixo aparece o estado da sincronização: "3 alterações por enviar" ou "Sincronizado às 18:42". Com rede, vê-se também o que outra pessoa riscou, e quem foi.

**Decisões:**
- **O preço só se pede ao ler o código:** riscar lendo o código abre um painel com a marca, o último preço nessa loja (já preenchido) e o botão "Riscar". Com um toque simples, risca sem perguntar nada. Pedir sempre o preço atrasava quem está com pressa; nunca o pedir deixava o histórico de preços vazio.
- **Código desconhecido sem rede:** sem rede não se criam produtos. O item entra como texto livre, já riscado, e o código não fica guardado. Para o pôr no stock, associa-se o item a um produto antes de arrumar, e o aviso de arrumar lembra-o. Guardar o código na nota seria um remendo.
- **Uma lista de cada vez,** com um seletor no topo. Quem está numa loja só precisa da lista dela, e uma vista com todas só faz ruído.
- **Os riscados descem:** vão para a secção "No carrinho", que se pode fechar, para a lista do que falta ir encolhendo.

## 2. Chegar a casa e arrumar

1. Com rede e com itens riscados, a lista mostra o botão "Arrumar 12 itens".
2. Se houver itens em texto livre riscados, em qualquer lista, a app avisa primeiro que eles saem da lista sem entrar no stock, e mostra-os. "Arrumar 12 itens" aceita; "Cancelar" volta à lista, onde se podem associar a um produto.
3. Um toque [aplica](stock.md#aplicar-a-lista) tudo, de todas as listas, com os valores por omissão. Aparece "12 itens arrumados · Desfazer", e a contagem inclui o texto livre.
4. Em «O que entrou», os lotes mostram o sítio e o motivo da próxima data. Destacam-se os que pedem rótulo, mesmo que já tenham um lembrete. Só com texto livre riscado, diz que não entrou nada.
5. Se a lista mudou entretanto (`409 list_changed`), a app sincroniza e tenta outra vez. Só pergunta alguma coisa se os itens riscados já não forem os mesmos, ou se houver texto livre riscado que o aviso não mostrou.
6. Sem rede, o botão fica desligado e diz "Arrumar precisa de rede".

**Decisões:**
- **Corrigir depois, em vez de rever antes:** a app aplica logo, e as correções fazem-se em "O que entrou". Um ecrã de revisão antes seria passado à frente quase sempre. As correções a um lote não ficam no histórico (ver [Editar um lote](stock.md#editar-um-lote)).
- A data é opcional. «Sem data», junto ao «Cancelar» do diálogo do rótulo, dispensa também o lembrete da casa desse lote.
- **O texto livre sai da lista sem associar, mas com aviso:** nem tudo o que se compra se quer no stock (o detergente, as pilhas, um presente), e obrigar a associar tudo era criar produtos só para limpar a lista. Antes, o texto livre ficava em "Por associar" depois de arrumar, e quem só o queria na lista tinha de o apagar à mão. Sair sem dizer nada também não serve: perdia-se sem se dar por isso o que se queria no stock, como o código desconhecido lido sem rede. Por isso a app avisa, e só arruma depois de se aceitar.

## 3. Ler um código

O botão para ler códigos aparece em todos os ecrãs do Android.

1. Lê-se o código. Com rede, a app pergunta ao servidor (`GET /barcodes/{code}`); sem rede, procura no telemóvel.
2. **Código conhecido:** abre a ficha rápida do produto, com quanto há, os lotes e as validades. As ações são gastar, abrir, comprar, deitar fora, mudar de sítio, acertar e pôr na lista. Congelar é mudar para o congelador, e descongelar é tirar de lá. As duas primeiras que se podem usar ficam à vista, a primeira em destaque; as outras ficam em "Mais", com "Deitar fora" no fim, a vermelho. Sem rede, a que fica à vista é "Pôr na lista", a única que funciona. "Gastar outra quantidade" e "Comprar outra quantidade", também em "Mais", pedem quanto, numa unidade do produto; comprar pede também a embalagem, o sítio e a validade (ver abaixo).
   - **Os lotes agrupam-se pelo que se vê na mão:** a embalagem e, numa família, a variedade. O título do grupo é a embalagem, com o nome que tem numa lista (ver [Regras comuns](#regras-comuns)), ou "Sem embalagem" nos lotes sem código; por baixo vêm quanto há, em embalagens, e a variedade, e à direita a validade mais próxima. Com lotes em mais do que um sítio, os grupos ficam em secções por sítio, cada uma com o ícone e o total; com um só, uma secção com o nome dele ("Despensa"), sem o total, diz onde. Dentro de cada secção, a ordem é a de uso.
   - **Tocar num grupo** abre os lotes dele, por baixo, cada um com quanto tem, a data de compra e a loja, e a validade. Um grupo de um só lote é o próprio lote, e tocar nele abre o painel.
   - **Tocar num lote** abre o painel desse lote: as mesmas ações, só sobre ele, e "Editar" (validade, data de compra, loja ou origem, embalagem, nota e, numa família, o produto). Num lote fechado, só se pode escolher uma embalagem de que ele tenha embalagens inteiras: 6 L aceita a de 1 L, e a de 400 ml aparece desligada. Gastar primeiro o Pingo Doce, em vez do Continente que a ordem de uso escolheria, é tocar no lote dele.
   - **Comprar diz a embalagem.** Chegando à ficha a ler um código, ou num produto com um só código, compra logo essa embalagem, e o botão diz qual: "Comprar Mimosa 1 L". Com dois ou mais, abre a lista das embalagens (a marca, o conteúdo e a imagem), a última comprada primeiro, e um toque escolhe e compra. No fim fica "Outra quantidade". Um produto sem códigos compra 1 unidade de visualização, como a fruta.
   - **Comprar outra quantidade** permite escolher embalagem, quantidade, sítio e rótulo. Alterar o sítio preserva a data escrita ou a escolha de a omitir. A data do rótulo e o lembrete da casa têm linhas separadas: o lembrete só aparece sem data do rótulo, e num sítio mais quente do que o perfil recomenda a app avisa, a amarelo, que a compra fica sem ele.
   - **Acertar** diz quanto há, com a forma das linhas das embalagens da ficha: uma linha por embalagem do produto (num pai, as da família, com a variedade), com as fechadas, em embalagens inteiras, e o que há aberto, numa unidade do produto; e a linha "Sem embalagem", com o fechado e o aberto, numa unidade do produto. Num produto sem códigos, ou contado à unidade, há uma linha só, com o fechado e o aberto; contado à unidade, as fechadas são unidades inteiras. Cada campo começa no que há agora, e o aberto vazio é nada aberto. Só o que mudar se acerta, tudo num batch: o que desce sai pela ordem de uso, o fechado que sobe entra com o código, no produto dele, ou sem código, e o aberto que sobe entra já aberto, com a validade de aberto. Um lote, no painel dele, acerta-se da mesma forma: fechado com código, em embalagens inteiras; fechado contado à unidade, em unidades inteiras; aberto, ou sem código, numa unidade do produto.
   - **Gastar, deitar fora e abrir também dizem de onde.** Escolhe-se entre os lotes que se distinguem na mão: os de outra embalagem (outro código) ou de outro sítio (o Congelador é um sítio), e, na ficha de um pai, os de outra variedade. Gastar e deitar fora acabam primeiro o que está aberto, por isso só contam os abertos, se houver; abrir conta os fechados. Se forem todos iguais na mão, a ação faz-se logo, pela ordem de uso, e o botão diz de onde: "Gastar Agros 1 L", "Abrir Mimosa 1 L". Se não, o botão diz só "Gastar" ou "Abrir" e abre a lista dos grupos, com o que expira primeiro em cima. Cada linha é como um lote da ficha: o título é quanto há, em embalagens, como na Despensa ("20 × 330 ml", "🔓 600 ml"); por baixo, cada detalhe com o seu ícone (na ficha de um pai, a variedade, e depois o sítio e a embalagem; "aberto" só fora das embalagens, que já têm o cadeado); a validade à direita. Um toque age no primeiro lote desse grupo, pela ordem de uso.
   - **Abrir pergunta o que se abriu e o que se gastou logo,** num painel com "Abri" e "Gastei", tudo num batch, porque quase sempre se abre para gastar: o copo de leite ao abrir o pacote, um terço da cebola. "Gastei" é opcional: vazio, só se abre; e não passa do que se abriu. O que se abre é fixo numa embalagem com código ("Abri 1 L"), num produto contado à unidade e num produto que se mostra numa unidade, como a cebola em "un" ("Abri 1 un"); num lote solto ao peso (as courgettes, um saco no congelador), diz-se quanto se abriu. Os dois campos estão na unidade em que o lote se mostra, e no Congelador na base. Uma embalagem que se mostra na base, como "Abri 500 g" num produto em kg, gasta-se também na base ("Gastei 350 g", e não 0,35 kg). O aviso diz as duas coisas: "Abriste 1 un de cebola e gastaste 75 g". Por presença, abre-se logo, sem painel.
   - Na ficha e em Hoje, **Abrir** mostra o percurso da porção aberta, como «Despensa → Frigorífico». A previsão vem do perfil captado na compra. Quando falta o prazo de uma embalagem, «Prazo do rótulo depois de aberto» abre-se num campo opcional, em horas ou em dias. Um prazo já guardado aparece sem pedir nova confirmação.
   - **Gastar um lote fechado sem código, em massa ou volume, pergunta quanto,** porque pode ser um frasco ou muitas courgettes, e o botão diz só "Gastar": na cebola em unidades, o campo começa em 1, e nos outros está vazio. Gastar uma parte de uma unidade ("0,5 un" de cebola) abre-a, com o resto aberto, também em "Gastar outra quantidade", se se escrever em "un". Deitar fora não pergunta, e tira o lote inteiro.
   - **O cabeçalho da ficha** tem a imagem pequena, à esquerda, e, na primeira linha, o total, grande, o da família, numa variedade ("7,6 L de 10 L de leite"), e o mínimo, numa etiqueta, a amarelo quando há menos; por baixo, as embalagens, a cinzento (ver [Em embalagens](#regras-comuns)), e o "manter sempre em casa". O que não couber na primeira linha passa para baixo do total.
   - **Uma família é uma ficha só, com a variedade no título:** "Leite ▾" em "Todas", e "Leite › Meio-gordo ▾" numa variedade, como o dono e o repositório no GitHub. Tocar no título abre o menu: "Todas" e as variedades, cada uma com a imagem e o total, e a aberta com o fundo de escolhida. "Todas" é a ficha do pai: o stock da família e os lotes de todas as variedades, cada grupo com o nome da sua; os do próprio pai dizem "Variedade desconhecida", sem lugar próprio na lista. Uma variedade é a ficha dela: o cabeçalho (a imagem, o total, o mínimo), os lotes e as ações são só dela. As ações, os painéis e "Editar" (o lápis, ao lado do título) são sempre os do produto do título. Em "Todas", tiram da família, e comprar escolhe entre as embalagens da família toda, com o nome da variedade: o lote fica no produto do código e, sem código, no pai. Escolher outra na lista não é navegar, e "Voltar" sai da família. Uma variedade na Despensa, ou um código lido de uma variedade, abre a ficha já nela.
   - **A descrição do produto** fica no fim da ficha, por baixo dos lotes, em markdown, como as instruções das receitas. Fica numa caixa, com o ícone de notas: com um título como o dos sítios, parecia mais um sítio. É o que se lê de vez em quando ("depois de aberto, no frigorífico"); no topo, afastava as ações e os lotes, que se usam sempre.
3. **Código desconhecido** (precisa de rede):
   1. a app pede a sugestão ao [Open Food Facts](open-food-facts.md) e mostra o nome, a marca, a embalagem e a imagem;
   2. pergunta "Que produto é?". Pesquisa-se nos produtos genéricos, já com o nome sugerido, ou cria-se um novo;
   3. ao criar o produto, a categoria propõe o perfil de conservação e as unidades. Uma variedade pode seguir o pai.
   4. a app cria o código com a marca e a embalagem sugeridas, importa a imagem e volta ao passo 2, já com o produto.

**Decisões:**
- **Ler primeiro e escolher a ação depois,** com a última ação usada em destaque. O Grocy Android pede o modo (comprar, consumir) antes de ler. Aqui, arrumar cinco compras fora da lista é só ler, tocar, ler, tocar.
- **Mudar de sítio** escolhe entre a Despensa, o Frigorífico e o Congelador, e para o Congelador pede a confirmação de uma congelação adequada. Ao sair do Congelador para o Frigorífico, o prazo depois de descongelado começa a contar, sem nada a confirmar. Ver [operações](conservacao.md#operações-e-seleção-automática).
- **Comprar escolhe a embalagem:** "Comprar 400 g" não dizia qual comprava, e comprava a do código preferido. Cada compra assim ficava registada com essa marca, por isso o preferido nunca mudava, mesmo depois de mudar de marca. Escolher custa um toque, mas só quando há mesmo escolha, e os lotes passam a dizer o que se comprou (ver [Produtos e códigos de barras](modelo-de-dados.md#produtos-e-códigos-de-barras)). Um engano corrige-se com "Desfazer", ou com a embalagem no "Editar" do lote.
- **Gastar e abrir perguntam pelo que se vê na mão:** o total ficava certo, mas, se se agarrava a Agros e a app tirava da Mimosa, os lotes ficavam errados, com a validade e o aberto na embalagem errada. Só a embalagem e o sítio contam, porque é o que distingue dois lotes ao pegar neles. Entre dois pacotes iguais no mesmo sítio, a ordem de uso decide sozinha, que é para isso que serve: gastar primeiro o que expira primeiro. Com um aberto, não pergunta, porque acaba-se o que está aberto, mesmo havendo fechados de outra marca. O sítio conta, mesmo perguntando mais vezes, porque o leite que se gasta é o do Frigorífico, e gastar do Congelador nunca devia acontecer sem se ver.
- **Os lotes da ficha em grupos, por sítio:** um a um, cada lote repetia a embalagem e o sítio ("Mimosa · 1 L · …0011" três vezes). Em grupos, a ficha diz o que há e onde, e cada lote fica a um toque. A Despensa já não mostra os sítios, por isso é aqui que se veem; mas são secções só quando há mais do que um, porque com um só repetiam-se em todas as linhas. A escolha da variedade no título substitui as secções por variedade, que deixaram de caber com as secções por sítio. Ficam de fora o código lido e a imagem grande no cabeçalho: a embalagem está nos grupos e no botão de comprar.
- **A variedade no título, e não fichas separadas, chips ou separadores:** com uma ficha por produto, passar do meio-gordo para o magro empilhava fichas, e as duas fichas eram quase iguais. Com chips que só filtrassem os lotes, a ficha ficava sempre com o cabeçalho do pai, e a imagem e o mínimo de uma variedade deixavam de se ver; e se os chips mudassem também as ações e o "Editar", nada no ecrã dizia que o alvo tinha mudado, e na Despensa os chips só filtram. Os separadores mostravam as variedades todas de relance, mas o título continuava a ser "Leite", e o lápis ao lado dele parecia editar a família mesmo com o meio-gordo aberto. Com o produto aberto no título ("Leite › Meio-gordo"), o lápis edita o que lá está escrito. Perde-se ver as variedades sem tocar, e mudar de variedade custa dois toques; numa família pequena é pouco, e o título diz sempre onde se está.
- **Comprar outra quantidade com a embalagem:** sem ela, seis pacotes comprados de uma vez ficavam um lote sem código, e a ficha mostrava "6 L" na linha sem código em vez de "6 × 1 L". Com uma embalagem, conta-se só em embalagens: "2,5 L de Mimosa" dariam duas embalagens fechadas e meia aberta.
- **Acertar com a forma das embalagens:** um inventário faz-se a contar os pacotes de cada marca na prateleira, e o que há aberto. Antes, acertava-se uma coisa de cada vez ("Tudo", uma embalagem ou "Sem embalagem"), e uma embalagem aceitava uma parte ("2,6"), que ficava num lote fechado com um resto. Com o fechado e o aberto à parte, o painel diz o que a ficha mostra, e o aberto que se acrescenta tem a validade de aberto. Perde-se a rapidez de um campo só, e "Tudo" deixa de existir num produto com códigos; a receita ainda acerta o total, quando falta um ingrediente.
- **Aberto é o que está aberto na base:** um lote acertado para 2,1 kg em pacotes de 1 kg mostrava "🔓 100 g", mas "Gastar" só procurava lotes abertos, e perguntava de onde com o cadeado à vista. Em vez de o cliente adivinhar as embalagens começadas pelo resto, o servidor abre o resto (ver [Lotes abertos](stock.md#lotes-abertos)), e o cadeado, o "Gastar", a receita e a ordem de uso olham todos para o mesmo.
- **Abrir e gastar um lote sem código perguntam quanto:** um lote sem código pode ser um frasco ou muitas peças, e abrir o lote inteiro deixava 2,1 kg de courgettes "abertos" por se cortar uma; o botão rápido gastava-as todas ("Gastar 2,4 kg"). Pela mesma razão, não abrem sozinhos ao gastar parte. A meia courgette faz-se no painel de abrir ("Abri 300 g", "Gastei 150 g"); a validade dela vem da regra de abertura, que pode ser herdada da categoria ("Fruta e legumes: aberto 3 dias"). Deitar fora continua a tirar o lote inteiro, porque o que se deita fora é quase sempre o lote que passou da data.
- **Abrir com "Abri" e "Gastei":** quase sempre se abre para gastar logo parte, e eram dois passos: abrir, e depois "Gastar outra quantidade", porque o "Gastar" rápido acaba o aberto inteiro. Antes, na cebola, houve "Quanto sobra?", mas obrigava a fazer a conta ao contrário e não servia aos produtos ao peso, em que o que sobra não diz quanto se abriu. Com os dois campos, diz-se o que se fez, pela ordem em que se fez, da mesma forma em todos os produtos. Abrir uma embalagem sem gastar custa mais um toque, porque antes se abria logo.
- **Na cebola, 1 un não abre sozinha:** a conversão (1 un = 150 g) é uma média, e 650 g de cebolas são quatro cebolas, e não quatro e um terço de uma cortada. Por isso o resto de uma unidade só abre quando se diz que se cortou: ao abrir, ou ao gastar uma parte. Nas contagens à unidade (os iogurtes), as quantidades são inteiras, e o resto abre sempre.
- **Comprar arredonda, acertar abre:** não há meias embalagens, por isso comprar 1,5 L com o código de 1 L, ou arrumar um item assim da lista, entra como 2 L. Acertar é diferente: diz o que está na prateleira, e o resto é uma embalagem começada, por isso abre-a.
- **Contado à unidade, abre-se uma unidade:** abrir o pack de 4 iogurtes não abre os iogurtes, e meio iogurte é um aberto. Por isso, o pack só conta para comprar. Bolachas contadas à unidade num pacote de 20, onde abrir o pacote importa, contam-se em pacotes ou ao peso.
- **Trocar a embalagem de um lote:** serve sobretudo para os lotes arrumados da lista sem ler o código, que entram sem embalagem ("Sem embalagem 6 L"): dizer que são Mimosa faz deles "6 × 1 L". Só servem as embalagens de que o lote tenha embalagens inteiras, para a troca não deixar um resto.
- **O total da família e o mínimo na linha do total:** por baixo das embalagens, o "de 10 L de leite" ficava longe do total a que se referia, e com várias linhas de embalagens no meio já não se lia como parte dele. O mínimo vai numa etiqueta, para não se ler como mais uma parte da frase, e fica a amarelo quando há menos, com o ícone de "Falta em casa".
- **O sítio sem "Em casa":** com um sítio só, a secção dizia "Em casa · Despensa". O "Em casa" não dizia nada que a ficha não dissesse, e confundia mais do que ajudava.
- **A lista dos grupos sem secções:** na ficha, os grupos ficam em secções por sítio, mas aqui o sítio e a variedade são detalhes da linha. Com secções, um grupo de outra variedade que expirasse antes ficava abaixo, e "a primeira é a que expira primeiro" deixava de valer para o resto da lista. Aqui escolhe-se de onde gastar, e para isso conta a validade. O título é sempre a quantidade, como nos lotes, e não a marca ou o produto, que mudavam de linha para linha consoante o lote tinha código.
- **O Open Food Facts sem perguntar:** para um código desconhecido, a app pede logo a sugestão. Também ao juntar um código à mão no formulário do produto, onde preenche a marca e o conteúdo que estiverem vazios (ver [Open Food Facts](open-food-facts.md#no-formulário-do-produto)). Antes, esse formulário não o procurava, e a marca e o conteúdo escreviam-se à mão mesmo quando o Open Food Facts os tinha. Uma casa que não o queira desliga-o no servidor (`OPEN_FOOD_FACTS_ENABLED`).
- **Na web não há câmara:** escreve-se o código no campo, ou usa-se um leitor USB.

## 4. Gastar no dia a dia

A app abre no "Hoje", que tem duas partes:
1. **O que pede atenção.** É calculado a partir dos lotes, por isso também funciona sem rede:
   - **Passou o prazo** para datas-limite e instruções em horas terminadas,
   - **Verificar** para lembretes, preferências ultrapassadas, datas antigas e condições pendentes,
   - **A acabar o prazo** para datas do rótulo e instruções nos próximos dias,
   - **Falta em casa:** produtos abaixo do stock mínimo, e os de "manter sempre em casa" sem nenhum lote. Os arquivados não contam.

   Nos três primeiros grupos, a validade fica numa etiqueta à direita, como na Despensa, a contar de hoje ("passou há 3 dias", "termina amanhã"). Por baixo, diz o que a data é: o rótulo, um lembrete da casa ou uma instrução. Um lote com uma condição por confirmar não tem etiqueta, porque o grupo já diz "Verificar". Gastar, abrir e deitar fora dizem a quantidade quando é conhecida. Em particular, "Deitar fora 6 un" tira o lote todo, mesmo ao lado de "Gastar 1 un". Abrir abre o painel de "Abri" e "Gastei", como na ficha, e gastar um lote fechado sem código, em massa ou volume, pergunta quanto. Em «Falta em casa», tem "Pôr na lista". Tocar na parte de cima de uma linha (a miniatura, o nome e o que diz por baixo) abre a ficha: é um só alvo, uma paragem só do Tab.

   Os botões de cada lote atuam sobre esse lote, por isso não dependem da escolha automática:
   - **Passou o prazo:** "Deitar fora" vem em destaque, e gastar fica ao lado, mais discreto.
   - **Verificar:** a app pergunta "Ainda está bom?", e as respostas têm o mesmo peso. Num lembrete da casa que chegou, ou numa condição por confirmar, "Sim, está bom" dispensa o lembrete ou confirma as condições, e o lote volta à escolha automática. Depois de uma data de preferência ou de um rótulo de tipo desconhecido, "Sim, gastar". O que só se resolve no lote (registar o rótulo, mudar de sítio, acabar de descongelar) tem "Ver lote", que abre a ficha com o painel desse lote.
   - **A acabar o prazo:** gastar, abrir e deitar fora.
2. **As refeições de hoje,** que vêm do plano e por isso precisam de rede. Tocar numa receita leva ao percurso 5.

Quando há largura para duas colunas, os lotes ficam à esquerda e as refeições à direita, com "Falta em casa" por baixo delas. Assim, mesmo com muitos lotes a acabar o prazo, vê-se logo o que se vai cozinhar.

A Despensa mostra os produtos com stock, com pesquisa e filtros por sítio e por categoria. Com a barra lateral, os filtros da Despensa passam para a linha seguinte quando não cabem. Num ecrã estreito, deslizam na horizontal. Tocar num produto abre a mesma ficha do percurso 3. No catálogo, tocar num produto abre o formulário.
- **Secções pela categoria raiz,** com o cabeçalho fixo ao deslizar: as mesmas da lista de compras.
- **Três filtros, cada um no seu chip:** "Categoria ▾", "Sítio ▾" e "Também sem stock". Os dois primeiros dizem o nome do filtro, ou o escolhido, e abrem um menu, que começa em "Todas as categorias" ou "Todos os sítios"; cada sítio tem o seu ícone. "Também sem stock" liga-se e desliga-se, e ligado tem o visto, como "Também arquivados" no catálogo e nas receitas (`ToggleChip`). Com um sítio escolhido, fica desligado e desmarcado: um produto sem stock não está em nenhum sítio, por isso não mudava nada. Ao voltar a "Todos os sítios", volta como estava.
- O **filtro de categoria** inclui as subcategorias. Mostra apenas os ramos com stock no sítio escolhido. Com «Também sem stock», inclui os ramos com produtos ativos mesmo que estejam esgotados. A seleção continua disponível para se poder limpar depois de gastar o último lote.
- A pesquisa encontra também as categorias. Por exemplo, «leguminosas» encontra o feijão e o grão-de-bico. Escrever na pesquisa mantém as opções do filtro.
- **Cada linha** tem o nome e, por baixo, o total, com as embalagens à direita dele, a cinzento (ver [Em embalagens](#regras-comuns)); à direita da linha, a validade mais próxima. Os sítios e o frio não aparecem: estão nos lotes da ficha, e sem eles a linha lê-se melhor. O congelado soma-se ao total, e só o aberto tem ícone, o cadeado.
- **Um pai** é uma linha com o stock da família, que se abre para mostrar as variedades com stock. A seta de abrir fica à direita, e os produtos sem variedades guardam o lugar dela, por isso a validade e o total ficam na mesma coluna em todos. As variedades ficam indentadas à esquerda pela mesma largura, e ocupam o lugar da seta à direita: têm a largura das outras linhas, só que deslocadas. Abertas, ligam-se ao pai por uma linha, como uma árvore: desce da imagem do pai e vira, com o canto redondo, para a imagem de cada variedade, e acaba na última. É o desenho da seta (↳) que marca a variedade nas outras listas. A linha é discreta, na cor dos contornos suaves, e para um pouco antes das imagens, sem lhes tocar. O catálogo mostra as famílias da mesma forma (`FamilyTree.kt`).

**Decisões:**
- **Sem a árvore indentada:** com quatro níveis, um telemóvel deixava de se ler. A raiz arruma, e o filtro desce aos níveis de baixo.
- **O sítio num menu, como a categoria:** os chips dos sítios ficavam na mesma fila que "Também sem stock", e não se via que eram dois filtros independentes. Com um chip por filtro, escolher um sítio custa mais um toque, mas os filtros leem-se melhor.
- **A Despensa não mostra o frio, só o aberto:** o congelado ia à parte, com o floco ("4 un  ❄ 100 g"), e era o único estado na linha, quando os sítios já não aparecem. Soma-se ao total, na unidade de visualização ("4,667 un"), mesmo com casas decimais. O cabeçalho da ficha também o soma ao total. O que está no Congelador vê-se na ficha, nas secções por sítio, ou com o filtro do sítio.
- **Todos os ramos da árvore com o canto redondo:** só a última variedade virava com o canto, e as do meio saíam da linha em ângulo reto. Com o mesmo canto em todas, cada ramo é a seta da variedade (↳).
- **Tocar num lote, e não mudar a ordem de uso:** a ordem de uso fica a mesma em todo o lado. Para usar outro lote, toca-se nele. Corrigir um lote registado mal é editá-lo, e não gastar e voltar a comprar.
- **Produtos sem código** (a fruta, os legumes da horta) criam-se no catálogo e entram em casa pela ficha, com "Comprar outra quantidade": 2 kg de courgettes de uma vez, com a validade. Sem stock, só aparecem na Despensa com "Também sem stock", e é por aí que se abre a ficha deles.
- **O catálogo abre o formulário, e não a ficha:** no catálogo arruma-se o que os produtos são (a unidade, o perfil, as embalagens), e as linhas das unidades, das categorias, das lojas e das refeições já abriam o formulário delas. Antes abria a ficha, porque o mais comum é ver quanto há e mexer no stock, e um produto sem código e sem stock só se encontrava no catálogo. Desde que a Despensa tem "Também sem stock", a ficha de qualquer produto está lá, e no catálogo editar passa de dois toques para um.
- **O "Hoje" como ecrã inicial:** abrir na Despensa mostrava uma lista com 200 produtos, que não diz o que fazer.
- **Os dias de aviso** são uma definição da casa, com 5 por omissão, como no Grocy. São da casa e não de cada pessoa, porque a despensa é a mesma para todos.
- A [origem da data](conservacao.md#o-que-a-data-significa) acompanha o lote. O tipo atual do catálogo não reclassifica compras antigas.
- **Os dois tipos de validade:**
  - se passou a data-limite (`use_by`), a ação em destaque é "Deitar fora";
  - se passou o "consumir de preferência antes de" (`best_before`), a app pergunta "Ainda está bom?" e mostra gastar e deitar fora com o mesmo peso.
- **A escolha automática não tira o gastar à mão:** um lote por verificar sai da escolha automática (o botão rápido da ficha, as receitas, o que falta), mas quem toca nele está a escolhê-lo, e o servidor aceita o `lotId`. Antes, o painel desligava "Gastar" e "Abrir" sem dizer porquê, e a carne picada que ainda estava boa só se usava depois de a "dispensar" no "Editar".
- **"Ainda está bom" responde-se onde se pergunta:** no "Hoje" e no painel do lote, com um toque. Por baixo, é uma correção do lote (`skipReview` ou `verifyConditions`), com o resto do lote como está. O "Editar" já não a repete: tinha uma caixa "Confirmo que foi bem guardado", a mesma pergunta noutro sítio.
- **O botão rápido gasta o que normalmente se acaba de uma vez:**
  - num produto contado à unidade, 1 unidade (1 ovo, 1 iogurte);
  - nos outros, 1 embalagem (o pacote de leite, o frasco): o `packQty` do código do lote (ver [Lotes abertos](stock.md#lotes-abertos)). Num aberto, o que resta dele, com ou sem código (a meia courgette);
  - num lote fechado sem código, em massa ou volume, pergunta quanto (ver [Ler um código](#3-ler-um-código));
  - o botão diz quanto gasta e de onde ("Gastar Agros 1 L"), ou pergunta de onde, quando há lotes que se distinguem na mão (ver [Ler um código](#3-ler-um-código)).

## 5. Cozinhar uma receita

1. Abre-se a receita a partir do "Hoje" ou do Plano, com as porções e a refeição do plano, ou das Receitas, com as porções da receita. As Receitas:
   - **por cima,** a pesquisa, que encontra o nome da receita ou o da [categoria](receitas.md#categorias), e três filtros, cada um no seu chip: "Tens tudo", "Até 30 min" e "Também arquivadas";
   - **uma secção por categoria,** com o cabeçalho fixo ao deslizar, pela ordem das categorias, e "Sem categoria" no fim. Numa casa que não usa as categorias, não há cabeçalhos;
   - **em grelha,** cada receita é um cartão com a fotografia (ou a inicial num fundo de cor, sem ela), o tempo, as porções e "tens tudo" ou quantos faltam: duas colunas no telemóvel, e as que couberem num ecrã largo;
   - **em lista,** cada receita é uma linha, com a fotografia pequena, o nome, o tempo e as porções e, à direita, o que falta. O botão no topo muda de uma vista para a outra, e mostra a vista para onde muda.
2. Os ingredientes aparecem [escalados](receitas.md#escalar), cada um com o seu estado: chega, não chega (com quanto há), q.b. ou "só ver se há". Mudar as porções recalcula tudo.
3. Enquanto a receita está aberta, o ecrã não se apaga.
4. Se faltar algum ingrediente, "Pôr na lista o que falta" acrescenta-o à lista que se escolher. Um ingrediente em falta que já está numa lista, ele ou uma variedade dele, di-lo na própria linha ("na lista Compras"), em vez de uma nota à parte que repetia a frase por cada um.
5. Um ingrediente genérico ("Arroz") diz de que variedade vai tirar, pela ordem de uso ("do agulha"), e deixa escolher outra com stock.
6. "Cozinhei" desconta logo e mostra "Descontado · Desfazer". Aberta a partir de uma refeição, a receita fica ligada a ela, que passa a estar [feita](plano.md#refeições-feitas). Aberta pela lista, se estiver no plano de hoje numa refeição por fazer, a app pergunta "É o almoço de hoje?".
7. Se o servidor responder que faltava stock (`missing`), a app avisa ("O stock dizia que não havia 200 g de farinha") e mostra "Acertar" em cada produto, sem obrigar.
8. Se a refeição já foi feita, a receita diz por quem e quando ("A Ana fez o almoço às 13:10"), e "Cozinhei" pergunta antes de cozinhar outra vez. Essa vez desconta, mas não marca nada.

**Decisões:**
- **"Pôr na lista o que falta"** cria itens manuais só com o que falta para esta receita, descontando o que já está nas listas. Se faltarem 400 g de farinha e já houver 100 g numa lista, os outros 300 g entram à parte na lista escolhida. O item dos 100 g não muda. É diferente do [o que falta](lista-de-compras.md#o-que-falta), que olha para o plano todo.
- **O "feito" vem do "Cozinhei":** não há outro botão. Desfazer o "Cozinhei" desmarca a refeição, e uma refeição feita deixa de contar para o [o que falta](lista-de-compras.md#o-que-falta). Assim, uma receita cozinhada hoje não volta à lista.
- **Duas pessoas a cozinhar a mesma refeição:** a segunda é avisada antes. Se as duas carregarem ao mesmo tempo, o servidor só liga uma (`409 meal_already_done`), e a app mostra o mesmo aviso.
- **Escrever receitas:** o formulário (ingredientes com produto, quantidade, unidade, secção e regra de stock) desenha-se para a web. No telemóvel também funciona, mas lá serve sobretudo para ler e cozinhar.
- **Um ingrediente tem sempre produto:** se o produto ainda não existe, cria-se no próprio formulário da receita (ver [Criar onde se escolhe](#regras-comuns)). Um ingrediente só com texto não contava para a disponibilidade, nem para o "Cozinhei", nem para o "Pôr na lista o que falta". O detalhe ("maduro", "da horta") vai na nota do ingrediente.
- **A variedade escolhe-se ao cozinhar, e não ao planear:** a receita no plano fica genérica. Fixá-la no plano repetia a escolha em todas as voltas da rotação, e o "o que falta" mandava comprar arroz agulha com basmati em casa. É ao cozinhar que se sabe qual está aberto.
- **Uma categoria por receita, que dá a secção:** porque uma, e não etiquetas, está em [receitas.md](receitas.md#categorias). No formulário, escolhe-se num chip, como a loja de um lote, e "Nova categoria…" cria-a ali (ver [Criar onde se escolhe](#regras-comuns)). Arrumam-se no catálogo, com o nome e a ordem, como as refeições do dia. O painel que escolhe a receita de uma refeição, no Plano, também as mostra por categoria, e tem a mesma pesquisa a partir de 8 receitas.
- **Os filtros saem dos dados:** "Tens tudo" usa o que falta, que a lista já traz de cada receita, e "Até 30 min" o tempo de preparação; uma receita sem tempo não conta como rápida. Não há um filtro de categoria: as secções já arrumam, e a pesquisa encontra a categoria ("sobremesas"). Com mais filtros, a fila de chips crescia sem ganhar nada.
- **Grelha ou lista, guardada no aparelho:** a grelha é para escolher pela fotografia ("o que me apetece?"), e a lista para encontrar pelo nome; num telemóvel, mostra o dobro das receitas de cada vez, e uma receita sem fotografia não gasta um cartão só com a inicial. A escolha é do aparelho, e não da conta, porque depende do ecrã: a mesma pessoa pode querer a lista no telemóvel e a grelha no computador. Começa na grelha.
- **A receita diz de onde veio:** o endereço que se escreve no formulário aparece na receita aberta, por baixo do tempo e das porções, com o nome do site ("pingodoce.pt"), e abre a receita original no browser. Antes, pedia-se e não aparecia em lado nenhum. Só se abrem endereços http e https; um sem esquema ("www.pingodoce.pt/…", como se costuma copiar) abre-se por https.

## 6. Planear a semana e encher a lista

1. O Plano mostra a semana, de segunda a domingo, por dia e por refeição (o [plano resolvido](plano.md#o-plano-de-uma-data)). As refeições alteradas só nesse dia aparecem assinaladas, e as feitas dizem quem as fez. Desliza-se para mudar de semana. Num ecrã largo, a semana é uma grelha, com as refeições nas linhas e os dias nas colunas, e hoje em destaque; uma refeição vazia é só um "+", que se destaca ao passar o rato, em vez de "Nada planeado" catorze vezes. No telemóvel, fica um cartão por dia.
2. Tocar numa refeição dá três opções: mudar só neste dia, saltá-la (jantar fora) e, se já tiver sido alterada, voltar à rotação.
3. A rotação edita-se à parte, numa grelha com as semanas do ciclo (A, B…), os dias e as refeições. Uma rotação nova ("Verão, a partir de 7 de junho") fecha sozinha a anterior.
4. Na lista, "Atualizar com o que falta" pergunta "Até quando?" e mostra um resumo: "5 novos, 2 atualizados, 1 retirado".
5. Os itens automáticos aparecem assinalados. Mudar-lhes o produto ou a quantidade passa-os a manuais.

**Decisões:**
- **"Até quando?":** os atalhos "1 semana" e "2 semanas" incluem 7 e 14 dias, contando com hoje. Também se pode escolher a data no calendário. Com compras semanais, um "dia habitual das compras" dava o mesmo.
- **"Só neste dia" vem primeiro:** a rotação muda-se na grelha, para não se alterarem todas as semanas B sem querer.
- **A grelha precisa de largura,** porque pode ter 8 semanas × 7 dias × 4 refeições. Num ecrã largo mostra as semanas todas; num estreito (o telemóvel), um dia de cada vez.
- **Só as quantidades:** um item automático mostra quanto falta, quanto a lista já cobre e quanto comprar. Dizer para que refeição é ("para a lasanha de quinta") obrigava a mudar o servidor, e fica para depois.

## 7. Primeira utilização

**No Android:**
1. Escreve-se o endereço do servidor, e a app pergunta-lhe se ainda falta configurá-lo (`GET /setup`).
2. **Casa nova:** a app pede o código de configuração e explica onde o encontrar (nos logs do servidor). Pede também o nome de utilizador, o nome e a password. Depois do [setup](autenticacao.md#primeiro-utilizador), entra sozinha.
3. **Casa que já existe:** entra-se com o utilizador e a password. O nome do dispositivo vem preenchido com o modelo do telemóvel ("Pixel 8") e pode mudar-se.
4. A primeira sincronização descarrega tudo, e a app mostra o progresso.
5. Numa casa vazia, a app propõe "Preparar a casa", com sugestões que se podem desmarcar:
   - as refeições do dia (Pequeno-almoço, Almoço, Lanche, Jantar), que o servidor não cria (ver [Refeições do dia](plano.md#refeições-do-dia));
   - categorias, com subcategorias e sugestões de conservação (ver [As categorias sugeridas](#as-categorias-sugeridas)),
   - os produtos básicos, só com as categorias (ver [Os produtos básicos](#os-produtos-básicos));
   - as lojas e a primeira lista.

   Este passo pode saltar-se.
6. No fim, abre o "Hoje".

**Na web:** é igual, mas sem o endereço, porque a app é servida pelo próprio servidor. É isso que permite o cookie `SameSite=Strict` (ver [Cookie da sessão web](autenticacao.md#cookie-da-sessão-web)).

**As outras pessoas:** quem já tem conta cria a conta de outra pessoa em Definições → Pessoas, com uma password inicial que lhe dá. A pessoa muda-a depois, se quiser.

**Token revogado:** a app volta ao ecrã de entrada sem apagar nada, nem o que falta enviar. Depois de se entrar outra vez, envia-o.

**Decisões:**
- **Uma só casa na v1:** uma pessoa em duas casas tem uma conta em cada uma, e cada casa pode estar noutro endereço (ver [Casas e utilizadores](arquitetura.md#casas-e-utilizadores)). Ligar a app a várias casas fica para depois.
- **HTTPS obrigatório** nas versões normais da app; HTTP só nas de desenvolvimento. O token do telemóvel não expira, por isso não pode passar em claro.
- **A password inicial não se muda à força:** obrigar exigia uma coluna e uma regra novas no servidor, e numa casa de 3–4 pessoas não compensa.

### As categorias sugeridas

O [catálogo inicial](../client/src/commonMain/kotlin/io/github/leand12/grocy/client/start/SuggestedCategories.kt) tem 14 secções e 26 subcategorias. As secções seguem a ordem de compra e são os cabeçalhos da Lista e da Despensa. As subcategorias ajudam a procurar e a filtrar. Um produto pode ficar diretamente na secção, como o arroz em Cereais e leguminosas.

| Secção | Subcategorias |
|---|---|
| Fruta e legumes | Fruta, Legumes, Ervas aromáticas, Cogumelos |
| Padaria e pastelaria | Pão e tostas, Pastelaria |
| Talho | Aves, Bovino, Suíno |
| Peixaria | Peixe, Marisco |
| Charcutaria | Enchidos |
| Laticínios e ovos | Queijos, Leite e natas |
| Refeições e preparados | Massas frescas, Refeições prontas |
| Cereais e leguminosas | Leguminosas, Cereais de pequeno-almoço, Frutos secos e sementes |
| Azeite, óleos e vinagre | — |
| Conservas | Azeitonas e pickles |
| Molhos e temperos | Sal e especiarias |
| Doces e snacks | Bolachas, Snacks salgados, Açúcar, mel e adoçantes |
| Bebidas | Café, chá e cacau, Bebidas alcoólicas |
| Congelados | — |

- Conservas e Congelados são secções da loja. Congelar peixe em casa mantém o produto na Peixaria. Os Congelados ficam no fim para serem os últimos a entrar no carrinho.
- As categorias sugerem perfis na criação do produto. «Leite e natas» sugere «Embalado refrigerado» para os frescos. Os dois básicos são UHT e têm o perfil próprio «Refrigerado depois de abrir».
- Os dias de revisão ficam no alimento que justifica o aviso. Ovos usam o rótulo e bacalhau pede que se especifique a apresentação. Ver [perfis e fontes](conservacao.md).
- **Só numa casa vazia,** como o resto deste passo. Numa casa que já existe, as categorias criam-se no catálogo.

### Os produtos básicos

Uma segunda escolha, que só se pode marcar com as categorias, cria 38 produtos genéricos que quase todas as casas têm (arroz, leite, ovos, azeite, sal, água…), cada um na sua categoria. A lista está no mesmo ficheiro.

- A primeira leitura do código pode ser associada a um produto genérico já criado.
- **Genéricos e sem mais nada:** sem marca, sem variedades e sem stock mínimo. As marcas entram como códigos de barras, as variedades criam-se quando fizerem falta (o produto passa a pai), e o mínimo depende de cada casa. Um produto que a casa não usa apaga-se, porque ainda não tem lotes.
- **Cada um diz a sua unidade e o seu modo,** em vez de usar as sugestões da categoria: o alho e os temperos contam-se por presença, a alface e o pão à unidade, e as natas em ml.
- Em **Conservação**, os [lembretes sugeridos](conservacao.md#de-onde-vêm-os-lembretes-dos-básicos) aparecem ligados e preenchidos. Podes mudar o número, desligar o interruptor ou repor a recomendação. Os cinco opcionais começam desligados e só contam depois de os ligares. Os prazos impressos registam-se no lote.
- **Uma conversão para unidades na fruta e nos legumes que se contam:** "1 batata ≈ 150 g" deixa uma receita pedir "2 batatas" e a lista pedir em kg. São médias, como o exemplo da batata em [Unidades](modelo-de-dados.md#unidades).
- **O grão e o feijão são os secos:** os cozidos são outros produtos, porque 100 g de seco não são 100 g de cozido.
- Os básicos deixam Congelados, Conservas e Refeições e preparados vazios. Em Doces e snacks só incluem o açúcar. As escolhas nestas secções dependem muito de cada casa.

## Fica para depois

- **Notificações das validades** ("3 produtos expiram amanhã"), geradas no telemóvel a partir dos lotes.
- **Dia habitual das compras,** para sugerir o "Até quando?".
- **Para que refeição é** um item automático.
- **Várias casas na mesma app.**
