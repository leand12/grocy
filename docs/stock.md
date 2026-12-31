# Stock

A API do stock cobre os lotes, as operações (comprar, consumir, deitar fora, abrir, mudar de sítio e acertar), o histórico, desfazer e aplicar a lista de compras. Cozinhar uma receita também é uma operação de stock e está em [receitas.md](receitas.md#cozinhar).
As tabelas e as regras gerais estão no [modelo de dados](modelo-de-dados.md#stock). Este documento descreve as rotas e as regras que o serviço aplica por cima delas.

O código está em `server/src/main/kotlin/…/stock/`.

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET /stock` | Resumo por produto com stock: quantidade, quantidade aberta, quantidade congelada (a dos lotes no Congelador) e próxima validade, só dos lotes do próprio produto (o de um pai não soma as variedades) |
| `GET /stock/lots` | Lotes com stock; filtro `productId`, e `includeEmpty=true` para ver também os esgotados |
| `PUT /stock/lots/{id}` | Editar a validade, a data de compra, a loja, o código, a nota e o produto (dentro da família) de um lote |
| `POST /stock/purchase` | Comprar fora da lista: cria um lote |
| `POST /stock/consume` | Consumir, ou deitar fora com `"spoiled": true` |
| `POST /stock/open` | Abrir |
| `POST /stock/transfer` | Mudar de sítio: congelar, descongelar, pôr no frio ou tirar do frio |
| `POST /stock/adjust` | Acertar o inventário de um produto, de um lote, ou o que há fechado e aberto de cada código |
| `GET /stock/batches` | Histórico, do mais recente para o mais antigo; filtros `productId` e `limit` (50 por omissão, até 200) |
| `POST /stock/batches/{id}/undo` | Desfazer um batch |
| `POST /shopping-lists/apply` | Aplicar ao stock os itens riscados de todas as listas |

**Respostas:**
- as operações e aplicar a lista respondem `201` com o batch criado: os movimentos, pela ordem em que aconteceram, e o estado atual dos lotes em que mexeram. É com isto que a app mostra o botão "Desfazer";
- editar um lote responde `200` com o lote, e desfazer responde `200` com o batch.

**Formato dos dados:** o do [catálogo](catalogo.md#rotas), mais:
- as datas em ISO 8601 (`"2026-11-29"`);
- os preços em euros, como texto decimal (`"1.99"`).

## Quantidades

- **No pedido:** `qty`, com um `unitId` opcional. Sem `unitId`, a quantidade está na unidade base do produto; com ele, o serviço converte pelas [regras de conversão](modelo-de-dados.md#unidades). Uma unidade que não sirva para o produto dá `400 unit_not_convertible`.
- **Nas respostas:** sempre na unidade base.
- **Presença:** um produto por presença não tem quantidade, por isso um pedido com `qty` é recusado (`400 invalid_quantity`).
- **Sem quantidade, uma embalagem:** comprar sem `qty` compra uma embalagem, que é a mesma regra de [aplicar a lista](modelo-de-dados.md#aplicar-ao-stock). Por ordem:
  1. o `packQty` do código indicado;
  2. o do [código preferido](modelo-de-dados.md#produtos-e-códigos-de-barras): o último comprado do produto ou, sem compras, o mais antigo; um pai sem códigos seus usa os da família;
  3. 1 unidade de visualização.

## Ordem de uso

Consumir, abrir, mudar de sítio e acertar para baixo tiram dos lotes por esta ordem:
1. os abertos primeiro;
2. a próxima data de atenção, com os prazos em horas a desempatar (sem data, no fim),
3. a compra mais antiga (sem data, no fim).

É a ordem do Grocy, sem a localização de consumo por omissão, que aqui não existe.
- **Restringir:** pode indicar-se um lote (`lotId`). Um lote que não seja do produto dá `404 lot_not_found`.
- **Sem stock que chegue:** a resposta é `409 not_enough_stock`, e nada muda.
- **Num pai, a família:** as operações sobre um pai tiram dos lotes dele e das variedades, todos pela mesma ordem, e `lotId` pode ser de qualquer um deles. Numa variedade, só dos lotes dela. É o que permite gastar "Batata" sem dizer qual.

## Lotes abertos

Um lote está aberto quando tem `openedOn` ou `preservation.openingUnknown`. Um acerto que regista uma unidade já aberta não inicia um prazo na hora do acerto.
- **A unidade de abertura** é o que se abre de cada vez num lote:
  - num produto contado à unidade, 1 un, mesmo num conjunto de iogurtes,
  - num lote com código, em massa ou volume, o `openingQty` ou, na sua ausência, o `packQty` do código captado à entrada,
  - num lote sem código, em massa ou volume, não há. Pode ser um frasco de molho ou 2,4 kg de courgettes, e o serviço não sabe qual.
- **Um lote fechado tem sempre um número certo de unidades de abertura.** Uma operação que deixe um resto (consumir, deitar fora, cozinhar, mudar parte de sítio, acertar ou abrir uma quantidade que não seja inteira) abre esse resto, no mesmo batch, como em [Abrir](#abrir). Comprar e aplicar a lista com um código não deixam resto, porque arredondam para embalagens inteiras (ver [Comprar](#comprar)). Se o perfil pedir outro sítio depois de aberto, a parte aberta muda de sítio, e um lembrete depois de aberto começa a contar; sem isso, o lote só fica marcado como aberto. Por exemplo:
  - num lote de 2 L com o código de um pacote de 1 L, consumir 250 ml abre 750 ml e deixa 1 L fechado;
  - acertar esse lote para 2,1 L abre os 100 ml que sobram;
  - num lote de 4 iogurtes, comer um não abre nada, e comer meio abre a outra metade;
  - no leite UHT («Refrigerado depois de abrir»), gastar 250 ml de um pacote de 1 L passa os outros 750 ml para o Frigorífico.
- **Os lotes sem código, em massa ou volume, nunca abrem sozinhos:** abrem-se com `POST /stock/open` e uma quantidade, ou acertando o que há aberto. Gastar uma courgette não abre as outras.
- **No Congelador,** abrir o resto só marca a abertura, como em [Abrir](#abrir).
- **Quem a garante:** o serviço, com testes em `StockTest`. Não é uma restrição da base, porque compara o lote com o código, que está noutra tabela, e um trigger seria lógica de negócio.

## Operações

Cada operação é um batch, e cada operação sobre um produto bloqueia a linha do topo da família (o pai, ou o próprio produto se não tiver pai) com `SELECT … FOR NO KEY UPDATE` antes de ler os lotes. Assim, duas pessoas nunca tiram do mesmo lote ao mesmo tempo, mesmo que uma gaste "Batata" e a outra "Batata roxa", e o bloqueio não impede ninguém de acrescentar o produto à lista. Aplicar a lista, cozinhar e desfazer bloqueiam vários topos, sempre pela ordem dos ids. Aplicar a lista e desfazer entram logo na [fila de escrita](lista-de-compras.md#fila-de-escrita), porque mexem em itens da lista.

### Comprar

`POST /stock/purchase` cria um lote, com um movimento `purchase`. Os campos em falta ficam com estes valores:

| Campo | Por omissão |
|---|---|
| `qty` | uma embalagem (ver [Quantidades](#quantidades)) |
| `storage` | o sítio (`ambient`, `fridge` ou `freezer`) que o perfil do código ou do produto pede; num perfil sem sítio («Definir no lote»), `ambient`. Outro sítio que não o pedido deixa o lote por verificar |
| `dateMode` | `auto`: sem data, o lembrete aplicável conta de `purchasedOn`. `skip` dispensa-o. `label` indica que `dueDate` é uma data impressa |
| `purchasedOn` | hoje |

Em `label`, indicar `labelKind` (`use_by`, `best_before` ou `unknown`) e `labelPrecision` (`day`, ou `month` e `year` para preferência). Para mês e ano envia-se o último dia. Uma `dueDate` só vem com `label` (`400 invalid_preservation`). A resposta distingue rótulo, instruções e lembrete em `preservation`. Ver [conservação](conservacao.md).

O código tem de pertencer ao produto comprado. Com código, arredonda-se para embalagens inteiras. Comprar 1,5 L com um código de 1 L regista 2 L. A loja, o preço e a nota são opcionais. Comprar o pai cria um lote no pai.

### Consumir e deitar fora

- **Por quantidade:** tira `qty` pela ordem de uso, com movimentos `consume`, ou `spoil` com `"spoiled": true`. Com `lotId` e sem `qty`, tira o lote inteiro.
- **Por presença:** acabou. Os lotes que "há" passam a 0: todos, ou o lote indicado.
- **A embalagem começada abre:** o que sobra de uma embalagem fechada fica aberto, no mesmo batch, com ou sem regra de abertura (ver [Lotes abertos](#lotes-abertos)). Deitar fora parte de uma embalagem também a abre. Um lote sem código, em massa ou volume, não abre.
- **Cortar numa unidade:** num produto em massa ou volume, gastar numa unidade de contagem (`unitId` "un", com a conversão do produto) diz que se cortou: se de um lote fechado sem código se tirar parte de uma unidade, o resto dela abre, no mesmo batch. 0,5 un de 450 g de cebolas tiram 75 g e abrem os outros 75 g dessa cebola. Não vale no congelador, nem em g, kg, ml ou L, nem ao comprar ou acertar, porque a conversão é uma média.

### Abrir

- **Lote novo:** tira dos lotes fechados pela ordem de uso e cria, por cada um, um lote aberto com os mesmos atributos, `openedOn` = hoje e `sourceLotId` = a origem. Os dois movimentos são `open`.
- **Sem `qty`:** abre uma unidade de abertura do primeiro lote fechado (ver [Lotes abertos](#lotes-abertos)): 1 un num produto contado à unidade, uma embalagem num lote com código, e o lote inteiro num lote sem código, em massa ou volume. Se o lote for mais pequeno do que isso, abre o lote inteiro.
- **Com `qty`:** abre essa quantidade. Num lote sem código, é a forma de abrir parte (meia courgette); num lote com código, uma quantidade que não seja de embalagens inteiras abre também o resto delas.
- **Gastar logo do aberto:** com `usedQty`, gasta-se isso do que se abriu, no mesmo batch, com movimentos `consume`: cortar uma cebola e usar um terço é abrir 150 g e gastar 50 g. Não pode passar de `qty` (`400 invalid_quantity`). É o "Gastei" do painel de abrir da app (ver [fluxos.md](fluxos.md#3-ler-um-código)).
- O rótulo permanece no lote. `afterOpenHours` conta desde a primeira abertura da unidade. Na ausência de instrução, pode haver um lembrete de abertura, com os dias em `preservation.openReviewDays`, copiados à entrada.
- Se `preservation.priorityOpenReviewOn` tiver uma data, o lote deixa de entrar na seleção automática a partir do dia seguinte. É um pedido de revisão, sem alterar a data-limite impressa. Aplica-se ao fiambre embalado dos básicos.
- O pedido pode acrescentar `afterOpenHours` à porção aberta e ao eventual resto aberto da mesma embalagem. Exige `lotId` e horas inteiras positivas (`400 invalid_preservation`). Se o lote já tiver uma instrução diferente, a operação falha com `409 invalid_preservation`. Corrige-se a indicação em [Editar um lote](#editar-um-lote). Desfazer repõe o lote original.
- A resposta do lote inclui em `preservation` o campo opcional `openStorage`: o sítio para onde vai a porção aberta, que o perfil indicou na compra. Sem ele, a porção fica no sítio do lote.
- **Por presença:** abre o primeiro lote fechado, ou o indicado, inteiro.
- **Já aberto:** um lote aberto não se abre outra vez (`409 lot_already_opened`).
- Abrir no Congelador mantém o sítio e o início da congelação.

### Mudar de sítio

`POST /stock/transfer` leva os lotes para outro dos três sítios, `toStorage` (`ambient`, `fridge` ou `freezer`): congelar, descongelar, pôr no frio ou tirar do frio.
- **Lotes novos:** tira `qty` dos lotes que ainda não estão nesse sítio, pela ordem de uso, e cria lotes novos lá. Ficam com os mesmos atributos, incluindo a abertura. Os dois movimentos são `transfer`.
- Para congelar em casa, `freezeConfirmed = true` confirma as condições. Sem ela, levar um lote para o Congelador dá `400 freeze_not_confirmed`. Com um limite já ultrapassado não se concede um novo prazo. A saída do Congelador inicia a descongelação. Ver [conservação](conservacao.md#operações-e-seleção-automática).
- **Restringir:** com `lotId` e sem `qty`, muda o lote inteiro.
- **Parte de uma embalagem:** levar parte de uma embalagem fechada abre-a, dos dois lados (ver [Lotes abertos](#lotes-abertos)).
- **Por presença:** muda os lotes inteiros: todos, ou o indicado.
- **Já lá:** mudar um lote para o sítio onde ele já está dá `400 same_place`.

### Acertar o inventário

Diz-se quanto há, e não quanto mudou. Os movimentos são `adjust`, e os de abrir um resto são `open`. O `unitId` vale para todas as quantidades do pedido.
- **Do produto:** `qty` é o novo total, que pode ser 0. É o que a receita usa quando falta um ingrediente.
  - Se baixar, tira a diferença pela ordem de uso.
  - Se subir, cria um lote sem código com a diferença. Aceita `storage` e `note`, com os valores por omissão de comprar, mas não tem data de compra. Num perfil sem sítio, e sem `storage`, o lote vai para o sítio dos outros lotes do produto, onde está o que se contou.
  - Num pai, o total é o da família, e o lote que sobe fica no pai.
- **De um lote:** com `lotId`, `qty` é a nova quantidade desse lote. Serve também para reavivar um lote esgotado.
- **Por partes:** `parts` diz o que passa a haver fechado (`closedQty`) e aberto (`openedQty`) em cada parte, todas num batch. É o painel "Acertar" da ficha (ver [fluxos.md](fluxos.md#3-ler-um-código)). Uma parte é:
  - os lotes de um código (`barcodeId`, do produto ou, num pai, da família). O que sobe fica com o código, no produto dele, e com o sítio que o perfil do código pede, como ao comprar;
  - os lotes sem código (`withoutBarcode: true`). O que sobe fica no produto pedido (num pai, no pai), sem código;
  - sem nenhum dos dois, todos os lotes, como num produto contado à unidade.

  O fechado que desce sai dos lotes fechados, e o aberto dos abertos, pela ordem de uso. O aberto que sobe é um lote novo, já aberto, com as regras de [Abrir](#abrir). Num perfil sem sítio, e sem `storage`, o que sobe vai para o sítio dos lotes da parte e, sem eles, dos do produto. Sem `closedQty`, ou sem `openedQty`, essa metade fica como está.
- **Restos:** um lote fechado que fique com um resto abre-o (ver [Lotes abertos](#lotes-abertos)).
- **Juntos não:** `parts` não vem com `qty` nem com `lotId`, as partes não repetem lotes (o mesmo código duas vezes, ou "todos" com outra) e uma parte não tem um código e `withoutBarcode` ao mesmo tempo. Qualquer destes dá `400 bad_request`; uma parte sem `closedQty` nem `openedQty` dá `400 invalid_quantity`.
- **Por presença:** leva `present` em vez de `qty`, e não leva `parts`. Sem lote indicado, `false` põe a 0 todos os lotes e `true` cria um lote, se ainda não houver nenhum.
- **Sem mudança:** se o stock já for esse, a resposta é `400 no_change`.

### Editar um lote

`PUT /stock/lots/{id}` substitui a data de compra, loja, código, preço e nota. Sem `productId`, o produto fica o mesmo. Para corrigir o rótulo, usar `dateMode`, `dueDate`, `labelKind` e `labelPrecision` como na compra. Sem uma alteração explícita, conserva-se o rótulo.
- `skipReview` permite dispensar ou voltar a ativar um lembrete sem apagar a data impressa. `openedAt` permite completar a abertura com um instante ISO 8601, e `openedOn` só com o dia (`AAAA-MM-DD`), num lote sem prazo em horas: um prazo em horas recusa-o, porque conta da hora. Os dois recusam o futuro. `verifyConditions` confirma uma revisão pendente, com o lote no sítio que o perfil pede.
- `afterOpenHours` e `afterThawHours` corrigem as instruções só deste lote. Com `updateInstructions = true` substituem-se as duas e uma omitida é removida. A troca do código num lote ainda fechado e sem congelação doméstica ou descongelação volta a ler as instruções sem mudar de sítio.
- **Preço:** guarda-se como ao comprar (ver [Preços](#preços)). Sem `pricePerQty`, é do lote como está agora; num lote esgotado, fica sem quantidade. Como um campo em falta fica vazio, quem só corrige outra coisa manda o preço e o `pricePerQty` como estavam, para o preço continuar a referir-se à mesma quantidade.
- **Reclassificar:** `productId` muda o lote para outro produto da família: do pai para uma variedade ("afinal era roxa"), de uma variedade para outra, ou de volta ao pai. Fora da família, a resposta é `400 not_in_family`. O código tem de ser do produto novo (`400 invalid_reference`); por isso, ao reclassificar, a app envia o código a NULL, a não ser que se escolha outro.
- **Código:** num lote fechado, o código novo tem de dar um número certo de embalagens: 6 L aceita o de 1 L, mas não o de 400 ml (`400 not_whole_packs`), porque o resto seria um aberto (ver [Lotes abertos](#lotes-abertos)). Num lote aberto, qualquer código do produto serve. É assim que um lote arrumado da lista sem ler o código ("Sem embalagem 6 L") passa a "6 × 1 L".
- **O que não muda aqui:** a quantidade muda só por operações, o sítio ao mudar de sítio e a abertura ao abrir. O painel do lote, na app, junta a edição e as operações sobre esse lote (ver [clientes.md](clientes.md#stock)).
- **Histórico:** as edições não ficam no histórico nem se desfazem (ver [Movimentos](modelo-de-dados.md#movimentos-stock_batch-stock_movement)).

## Preços

- **No código:** `Money`, do módulo `shared`, guarda cêntimos num `Long`, o mesmo que `numeric(10,2)`. Um preço com mais de 2 casas decimais dá `400 invalid_price`.
- **Guardados por quantidade:** num lote por quantidade, um preço sem `pricePerQty` é do lote inteiro, e o serviço guarda `pricePerQty` = a quantidade do lote. Por exemplo, "5,34 € por 6 L" fica com `price` 5.34 e `pricePerQty` 6000. Assim, abrir ou transferir parte do lote copia os dois valores, e o preço continua certo.
- **Presença:** um lote por presença não tem quantidade, por isso o preço fica como veio.
- **`pricePerQty`:** está na unidade base e só vem com `price` (`400 invalid_price`).
- **Por kg, litro ou unidade:** um preço escrito assim nos clientes vem com `pricePerQty` = 1 kg, 1 L ou 1 un na unidade base (1000 g, 1000 ml ou 1 un). Por exemplo, "2,49 €/kg" num lote de 600 g fica com `price` 2.49 e `pricePerQty` 1000, e o lote custou 1,49 €. Guarda-se o que se escreveu, sem converter para a embalagem ou para o kg, porque converter arredonda ao cêntimo: 5,35 € por 6 L dá 0,89 €/L, que volta a dar 5,34 €. O servidor não distingue os dois casos, porque `pricePerQty` já dizia a que quantidade se refere o preço. Por isso o esquema não mudou.
- **Último preço:** continua a ser o do lote mais recente sem `sourceLotId` (ver [Lotes](modelo-de-dados.md#lotes-stock_lot)).

## Desfazer

`POST /stock/batches/{id}/undo` faz quatro passos:
1. **Repõe as quantidades:** percorre os movimentos do último para o primeiro e devolve cada lote a `qtyBefore`, se ainda estiver em `qtyAfter`. Se algum lote mudou depois do batch, a resposta é `409 undo_conflict` e nada muda; desfaz-se primeiro o batch que veio a seguir.
2. **Apaga os lotes que o batch criou:** são os que voltam a 0 e só têm movimentos deste batch ou de batches já desfeitos. Os movimentos deles vão com eles (cascata), e o telemóvel recebe o apagamento. Assim, uma compra desfeita não fica no histórico nem conta para o último preço.
3. **Devolve os itens da lista:** os itens que o batch aplicou voltam à lista, riscados. A limpeza apaga os itens aplicados ao fim de 7 dias; depois disso, desfazer só repõe os lotes (ver [Limpezas](lista-de-compras.md#limpezas)). Só pode haver um item automático por produto: se, entretanto, o [cálculo do que falta](lista-de-compras.md#o-que-falta) criou outro, esse novo é apagado, porque foi calculado a partir de um stock que se está a desfazer. Se o novo já estiver no carrinho, fica, e o antigo volta como manual.
4. **Marca o batch:** `undoneAt` fica com a data. Desfazer outra vez dá `409 already_undone`.

O histórico (`GET /stock/batches`) não mostra os batches que ficaram sem movimentos, como uma compra desfeita. A exceção é cozinhar para uma refeição sem nada a descontar: o batch não tem movimentos, mas marca a refeição como feita, por isso aparece e desfaz-se como os outros (ver [Refeições feitas](plano.md#refeições-feitas)).

## Aplicar a lista

`POST /shopping-lists/apply` recebe `{"items": [{"id": "…", "version": 42}, …]}`: os itens riscados e ainda não aplicados de todas as listas, com a versão que a app está a mostrar.
O fluxo está em [Aplicar ao stock](modelo-de-dados.md#aplicar-ao-stock); aqui ficam os pormenores:
- **Conferir:** os itens têm de ser exatamente os do servidor, nas mesmas versões. Se faltar um, sobrar um ou uma versão for diferente, a resposta é `409 list_changed`, e a app sincroniza antes de tentar outra vez.
- **Lotes:** cria um lote por item com produto, como numa compra. Leva a loja da lista do item, o código lido e o preço do item, e um item sem quantidade conta como uma embalagem. Com o código lido, a quantidade do item sobe para embalagens inteiras dele, como ao comprar. O sítio e a validade são os de uma compra: o perfil do código lido, se tiver um, escolhe o sítio.
- **Texto livre:** os itens sem produto saem da lista sem entrar no stock. O batch marca-os como aos outros, e por isso desfazer devolve-os à lista, riscados. Associar um item a um produto não é obrigatório: serve para o que se quer no stock, e não para o que só se quer comprar, como o detergente ou as pilhas. A app avisa antes de arrumar (ver [fluxos.md](fluxos.md#2-chegar-a-casa-e-arrumar)).
- **Só texto livre:** o batch fica sem movimentos. O histórico não o mostra, como acontece com uma compra desfeita, mas o "Desfazer" do aviso funciona.
- **Nada para aplicar:** sem itens riscados, a resposta é `400 nothing_to_apply`.

## "Hoje"

As datas civis seguem o fuso da casa (`TIME_ZONE`, por omissão `Europe/Lisbon`). Os prazos em horas contam desde instantes e chegam ao cliente em UTC.

## Erros

| Código | Estado | Quando |
|---|---|---|
| `not_enough_stock` | 409 | os lotes não chegam para a quantidade pedida |
| `not_in_family` | 400 | reclassificar um lote para um produto de outra família |
| `lot_already_opened` | 409 | abrir um lote que já está aberto |
| `undo_conflict` | 409 | um lote do batch mudou depois dele |
| `already_undone` | 409 | o batch já foi desfeito |
| `list_changed` | 409 | os itens riscados não batem com os do servidor |
| `nothing_to_apply` | 400 | não há itens riscados |
| `no_change` | 400 | acertar para o valor que já está |
| `not_whole_packs` | 400 | trocar o código de um lote fechado por um de que ele não tenha embalagens inteiras |
| `same_place` | 400 | mudar um lote para o sítio onde ele já está |
| `invalid_quantity` | 400 | quantidade mal escrita, em falta ou num produto por presença, ou uma parte do acertar sem quantidades |
| `invalid_preservation` | 400 | modo de data, precisão do rótulo, duração ou confirmação incompatível com o lote |
| `invalid_price`, `invalid_date` | 400 | preço ou data mal escritos |
| `lot_not_found`, `batch_not_found`, `product_not_found` | 404 | o lote, o batch ou o produto não existe |

Os erros genéricos (`invalid_reference`, `invalid_id`, `invalid_value`…) são os do [catálogo](catalogo.md#erros).

## Fica para depois

- **Editar o preço de um lote.**
