# Stock

A API do stock cobre os lotes, as operações (comprar, consumir, deitar fora, abrir, transferir e acertar), o histórico, desfazer e aplicar a lista de compras. Cozinhar uma receita também é uma operação de stock e está em [receitas.md](receitas.md#cozinhar).
As tabelas e as regras gerais estão no [modelo de dados](modelo-de-dados.md#stock). Este documento descreve as rotas e as regras que o serviço aplica por cima delas.

O código está em `server/src/main/kotlin/…/stock/`.

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET /stock` | Resumo por produto com stock: quantidade, quantidade aberta, quantidade congelada e próxima validade, só dos lotes do próprio produto (o de um pai não soma as variedades) |
| `GET /stock/lots` | Lotes com stock; filtros `productId` e `locationId`, e `includeEmpty=true` para ver também os esgotados |
| `PUT /stock/lots/{id}` | Editar a validade, a data de compra, a loja, o código, a nota e o produto (dentro da família) de um lote |
| `POST /stock/purchase` | Comprar fora da lista: cria um lote |
| `POST /stock/consume` | Consumir, ou deitar fora com `"spoiled": true` |
| `POST /stock/open` | Abrir |
| `POST /stock/freeze` | Congelar |
| `POST /stock/thaw` | Descongelar |
| `POST /stock/transfer` | Transferir para outra localização |
| `POST /stock/adjust` | Acertar o inventário de um produto ou de um lote |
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
  2. o do [código preferido](modelo-de-dados.md#produtos-e-códigos-de-barras): o favorito ou, sem favorito, o mais comprado do produto (num empate, o mais antigo) e, num pai, da família;
  3. 1 unidade de visualização.

## Ordem de uso

Consumir, abrir, transferir e acertar para baixo tiram dos lotes por esta ordem:
1. os abertos primeiro;
2. a validade mais próxima (sem validade, no fim);
3. a compra mais antiga (sem data, no fim).

É a ordem do Grocy, sem a localização de consumo por omissão, que aqui não existe.
- **Restringir:** pode indicar-se uma localização (`locationId`) ou um lote (`lotId`). Um lote que não seja do produto dá `404 lot_not_found`.
- **Sem stock que chegue:** a resposta é `409 not_enough_stock`, e nada muda.
- **Num pai, a família:** as operações sobre um pai tiram dos lotes dele e das variedades, todos pela mesma ordem, e `lotId` pode ser de qualquer um deles. Numa variedade, só dos lotes dela. É o que permite gastar "Batata" sem dizer qual.

## Operações

Cada operação é um batch, e cada operação sobre um produto bloqueia a linha do topo da família (o pai, ou o próprio produto se não tiver pai) com `SELECT … FOR NO KEY UPDATE` antes de ler os lotes. Assim, duas pessoas nunca tiram do mesmo lote ao mesmo tempo, mesmo que uma gaste "Batata" e a outra "Batata roxa", e o bloqueio não impede ninguém de acrescentar o produto à lista. Aplicar a lista, cozinhar e desfazer bloqueiam vários topos, sempre pela ordem dos ids. Aplicar a lista e desfazer entram logo na [fila de escrita](lista-de-compras.md#fila-de-escrita), porque mexem em itens da lista.

### Comprar

`POST /stock/purchase` cria um lote, com um movimento `purchase`. Os campos em falta ficam com estes valores:

| Campo | Por omissão |
|---|---|
| `qty` | uma embalagem (ver [Quantidades](#quantidades)) |
| `frozen` | o `frozen` do código indicado; sem código, `false` |
| `dueDate` | hoje + os dias da regra `purchase` do produto (`freeze`, se o lote entra congelado); sem validade, se ela disser isso ou se não houver nenhuma |
| `locationId` | a localização da regra `purchase` do produto (`freeze`, se o lote entra congelado), se houver |
| `purchasedOn` | hoje |

As regras são as efetivas, já com a herança (ver [Valores herdados](modelo-de-dados.md#valores-herdados)). São só uma proposta: a validade e a localização que vêm no pedido ganham à regra. Um lote que entra congelado fica com `frozenOn` = `purchasedOn`. `frozen` também serve sem código, para o peixe que já se compra congelado. O `barcodeId` (a marca comprada) tem de ser do produto. A loja, o preço e a nota são opcionais. Comprar um pai cria o lote no pai: é a batata de variedade desconhecida.

### Consumir e deitar fora

- **Por quantidade:** tira `qty` pela ordem de uso, com movimentos `consume`, ou `spoil` com `"spoiled": true`. Com `lotId` e sem `qty`, tira o lote inteiro.
- **Por presença:** acabou. Os lotes que "há" passam a 0: todos, os da localização indicada ou o lote indicado.
- **A embalagem começada abre:** se o produto tem uma regra `open` efetiva (de validade ou de localização), consumir parte de um lote fechado abre o resto da embalagem começada, no mesmo batch, como em [Abrir](#abrir). A embalagem é:
  - o `packQty` do código do lote;
  - sem código, 1 un, num produto contado à unidade;
  - sem código, em massa ou volume, o lote inteiro, que é um só recipiente.

  Por exemplo:
  - num lote de 2 L com o código de um pacote de 1 L, consumir 250 ml abre 750 ml e deixa 1 L fechado;
  - num lote de 3 frascos de doce sem código, usar um frasco inteiro não abre nada, e usar meio abre a metade que sobra;
  - num produto sem regras de abertura, como as peras do pomar, nada abre sozinho;
  - na lata de atum, com `open` → Frigorífico, gastar metade passa a outra metade para o frigorífico.

  Deitar fora parte de uma embalagem também a abre. Num lote congelado, abrir a embalagem começada é como em [Abrir](#abrir): só marca a abertura.

### Abrir

- **Lote novo:** tira dos lotes fechados pela ordem de uso e cria, por cada um, um lote aberto com os mesmos atributos, `openedOn` = hoje e `sourceLotId` = a origem. Os dois movimentos são `open`.
- **Sem `qty`:** abre uma embalagem do primeiro lote fechado, com a definição de embalagem acima. Se o lote for mais pequeno do que isso, abre o lote inteiro.
- **Validade:** passa a `min(validade, hoje + dias)`, com os dias da regra `open` efetiva. Sem ela, ou com ela a "sem validade", fica igual.
- **Localização:** passa à da regra `open` efetiva. Sem ela, ou com ela a NULL, fica onde estava. Se não for a certa (um segundo frigorífico), muda-se depois, ou desfaz-se.
- **Por presença:** abre o primeiro lote fechado, ou o indicado, inteiro.
- **Já aberto:** um lote aberto não se abre outra vez (`409 lot_already_opened`).
- **Congelado:** abrir um lote congelado só marca a abertura. A validade e a localização ficam, porque o saco aberto continua no congelador.

### Congelar e descongelar

As regras gerais estão em [Congelado](modelo-de-dados.md#congelado).
- **Lote novo:** congelar tira dos lotes não congelados, pela ordem de uso, e cria, por cada um, um lote com os mesmos atributos, `frozenOn` = hoje e `sourceLotId` = a origem. Descongelar faz o mesmo com os congelados, e o lote novo fica com `frozenOn` NULL. Os movimentos são `freeze` e `thaw`.
- **Quanto:** `qty`, ou `lotId` sem `qty` para o lote inteiro, como ao transferir. Sem nenhum dos dois, a resposta é `400 invalid_quantity`. `locationId` restringe a origem.
- **Validade:** congelar dá `hoje + dias` da regra `freeze` efetiva, mesmo que seja depois da validade que o lote tinha. Descongelar dá `min(validade, hoje + dias)`, com a regra `thaw`. Sem regra, ou com ela a "sem validade", fica igual. Depois, muda-se no lote, se for preciso.
- **Localização:** passa à da regra efetiva. Sem ela, ou com ela a NULL, fica onde estava.
- **A abertura** fica como estava.
- **Por presença:** congela ou descongela os lotes inteiros: todos, os da localização indicada ou o lote indicado.
- **Já no estado:** um `lotId` já congelado dá `409 lot_already_frozen` ao congelar, e um não congelado dá `409 lot_not_frozen` ao descongelar.
- **Congelar outra vez** o que já foi descongelado é permitido: o serviço não sabe se é seguro.

### Transferir

- **Lotes novos:** tira `qty` dos lotes que ainda não estão no destino, pela ordem de uso, e cria lotes novos em `toLocationId`. Ficam com os mesmos atributos, incluindo a abertura, o congelado e a validade. Os dois movimentos são `transfer`. Transferir não congela nem descongela.
- **Restringir:** com `lotId` e sem `qty`, transfere o lote inteiro; `fromLocationId` restringe a origem.
- **Por presença:** transfere os lotes inteiros: todos, os da origem ou o indicado.
- **Já no destino:** transferir um lote para onde ele já está dá `400 same_location`.

### Acertar o inventário

Diz-se quanto há, e não quanto mudou. Os movimentos são `adjust`.
- **Do produto:** `qty` é o novo total, que pode ser 0.
  - Se baixar, tira a diferença pela ordem de uso, sem abrir nada.
  - Se subir, cria um lote com a diferença. Aceita `dueDate`, `locationId` e `note`, com os valores por omissão de comprar, mas não tem data de compra e não entra congelado.
  - Num pai, o total é o da família, e o lote que sobe fica no pai.
- **De um lote:** com `lotId`, `qty` é a nova quantidade desse lote. Serve também para reavivar um lote esgotado.
- **Por presença:** leva `present` em vez de `qty`. Sem lote indicado, `false` põe a 0 todos os lotes e `true` cria um lote, se ainda não houver nenhum.
- **Sem mudança:** se o stock já for esse, a resposta é `400 no_change`.

### Editar um lote

`PUT /stock/lots/{id}` substitui a validade, a data de compra, a loja, o código, a nota e o produto. Um campo em falta fica vazio; sem `productId`, o produto fica o mesmo.
- **Reclassificar:** `productId` muda o lote para outro produto da família: do pai para uma variedade ("afinal era roxa"), de uma variedade para outra, ou de volta ao pai. Fora da família, a resposta é `400 not_in_family`. O código tem de ser do produto novo (`400 invalid_reference`); por isso, ao reclassificar, a app envia o código a NULL, a não ser que se escolha outro.
- **O que não muda aqui:** a quantidade muda só por operações, a localização ao transferir, a abertura ao abrir e o congelado ao congelar e descongelar. O painel do lote, na app, junta a edição e as operações sobre esse lote (ver [clientes.md](clientes.md#stock)).
- **Histórico:** as edições não ficam no histórico nem se desfazem (ver [Movimentos](modelo-de-dados.md#movimentos-stock_batch-stock_movement)).

## Preços

- **No código:** `Money`, do módulo `shared`, guarda cêntimos num `Long`, o mesmo que `numeric(10,2)`. Um preço com mais de 2 casas decimais dá `400 invalid_price`.
- **Guardados por quantidade:** num lote por quantidade, um preço sem `pricePerQty` é do lote inteiro, e o serviço guarda `pricePerQty` = a quantidade do lote. Por exemplo, "5,34 € por 6 L" fica com `price` 5.34 e `pricePerQty` 6000. Assim, abrir ou transferir parte do lote copia os dois valores, e o preço continua certo.
- **Presença:** um lote por presença não tem quantidade, por isso o preço fica como veio.
- **`pricePerQty`:** está na unidade base e só vem com `price` (`400 invalid_price`).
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
- **Lotes:** cria um lote por item com produto, como numa compra. Leva a loja da lista do item, o código lido e o preço do item, e um item sem quantidade conta como uma embalagem. Se o código lido for congelado, o lote entra congelado, com as regras `freeze`.
- **Texto livre:** os itens sem produto ficam na lista, e a resposta traz os ids deles em `pendingItemIds`.
- **Nada para aplicar:** sem itens riscados com produto, a resposta é `400 nothing_to_apply`.

## "Hoje"

As validades, as datas de compra e as de abertura usam a data no fuso da casa: a variável `TIME_ZONE`, que por omissão é `Europe/Lisbon` (ver o [README](../README.md#configuração-do-servidor)). Nos testes, o relógio é fixo.

## Erros

| Código | Estado | Quando |
|---|---|---|
| `not_enough_stock` | 409 | os lotes não chegam para a quantidade pedida |
| `not_in_family` | 400 | reclassificar um lote para um produto de outra família |
| `lot_already_opened` | 409 | abrir um lote que já está aberto |
| `lot_already_frozen`, `lot_not_frozen` | 409 | congelar um lote congelado, ou descongelar um que não está |
| `undo_conflict` | 409 | um lote do batch mudou depois dele |
| `already_undone` | 409 | o batch já foi desfeito |
| `list_changed` | 409 | os itens riscados não batem com os do servidor |
| `nothing_to_apply` | 400 | não há itens riscados com produto |
| `no_change` | 400 | acertar para o valor que já está |
| `same_location` | 400 | transferir um lote para onde ele já está |
| `invalid_quantity` | 400 | quantidade mal escrita, em falta ou num produto por presença |
| `invalid_price`, `invalid_date` | 400 | preço ou data mal escritos |
| `lot_not_found`, `batch_not_found`, `product_not_found` | 404 | o lote, o batch ou o produto não existe |

Os erros genéricos (`invalid_reference`, `invalid_id`, `invalid_value`…) são os do [catálogo](catalogo.md#erros).

## Fica para depois

- **Editar o preço de um lote.**
