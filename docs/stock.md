# Stock

A API do stock cobre os lotes, as operações (comprar, consumir, deitar fora, abrir, transferir e acertar), o histórico, desfazer e aplicar a lista de compras. Cozinhar uma receita também é uma operação de stock e está em [receitas.md](receitas.md#cozinhar).
As tabelas e as regras gerais estão no [modelo de dados](modelo-de-dados.md#stock). Este documento descreve as rotas e as regras que o serviço aplica por cima delas.

O código está em `server/src/main/kotlin/…/stock/`.

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET /stock` | Resumo por produto com stock: quantidade, quantidade aberta e próxima validade |
| `GET /stock/lots` | Lotes com stock; filtros `productId` e `locationId`, e `includeEmpty=true` para ver também os esgotados |
| `PUT /stock/lots/{id}` | Editar a validade, a data de compra, a loja, o código e a nota de um lote |
| `POST /stock/purchase` | Comprar fora da lista: cria um lote |
| `POST /stock/consume` | Consumir, ou deitar fora com `"spoiled": true` |
| `POST /stock/open` | Abrir |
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
  2. o do código favorito ou, sem favorito, do mais comprado (num empate, do mais antigo);
  3. 1 unidade de visualização.

## Ordem de uso

Consumir, abrir, transferir e acertar para baixo tiram dos lotes por esta ordem:
1. os abertos primeiro;
2. a validade mais próxima (sem validade, no fim);
3. a compra mais antiga (sem data, no fim).

É a ordem do Grocy, sem a localização de consumo por omissão, que aqui não existe.
- **Restringir:** pode indicar-se uma localização (`locationId`) ou um lote (`lotId`). Um lote que não seja do produto dá `404 lot_not_found`.
- **Sem stock que chegue:** a resposta é `409 not_enough_stock`, e nada muda.

## Operações

Cada operação é um batch, e cada operação sobre um produto bloqueia a linha dele (`SELECT … FOR NO KEY UPDATE`) antes de ler os lotes. Assim, duas pessoas nunca tiram do mesmo lote ao mesmo tempo, e o bloqueio não impede ninguém de acrescentar o produto à lista. Aplicar a lista e desfazer bloqueiam vários produtos, sempre pela ordem dos ids, e entram logo na [fila de escrita](lista-de-compras.md#fila-de-escrita), porque mexem em itens da lista.

### Comprar

`POST /stock/purchase` cria um lote, com um movimento `purchase`. Os campos em falta ficam com estes valores:

| Campo | Por omissão |
|---|---|
| `qty` | uma embalagem (ver [Quantidades](#quantidades)) |
| `dueDate` | hoje + `defaultDueDays` do produto, se estiver definido |
| `locationId` | a localização por omissão do produto |
| `purchasedOn` | hoje |

O `barcodeId` (a marca comprada) tem de ser do produto. A loja, o preço e a nota são opcionais.

### Consumir e deitar fora

- **Por quantidade:** tira `qty` pela ordem de uso, com movimentos `consume`, ou `spoil` com `"spoiled": true`. Com `lotId` e sem `qty`, tira o lote inteiro.
- **Por presença:** acabou. Os lotes que "há" passam a 0: todos, os da localização indicada ou o lote indicado.
- **A embalagem começada abre:** se o produto tem `defaultDueDaysAfterOpen`, consumir parte de um lote fechado abre o resto da embalagem começada, no mesmo batch, e a validade fica a de aberto. A embalagem é:
  - o `packQty` do código do lote;
  - sem código, 1 un, num produto contado à unidade;
  - sem código, em massa ou volume, o lote inteiro, que é um só recipiente.

  Por exemplo:
  - num lote de 2 L com o código de um pacote de 1 L, consumir 250 ml abre 750 ml e deixa 1 L fechado;
  - num lote de 3 frascos de doce sem código, usar um frasco inteiro não abre nada, e usar meio abre a metade que sobra;
  - num produto sem dias depois de aberto, como as peras do pomar, nada abre sozinho.

  Deitar fora parte de uma embalagem também a abre.

### Abrir

- **Lote novo:** tira dos lotes fechados pela ordem de uso e cria, por cada um, um lote aberto com os mesmos atributos, `openedOn` = hoje e `sourceLotId` = a origem. Os dois movimentos são `open`.
- **Sem `qty`:** abre uma embalagem do primeiro lote fechado, com a definição de embalagem acima. Se o lote for mais pequeno do que isso, abre o lote inteiro.
- **Validade:** passa a `min(validade, hoje + defaultDueDaysAfterOpen)`. Sem dias depois de aberto, fica igual.
- **Por presença:** abre o primeiro lote fechado, ou o indicado, inteiro.
- **Já aberto:** um lote aberto não se abre outra vez (`409 lot_already_opened`).

### Transferir

- **Lotes novos:** tira `qty` dos lotes que ainda não estão no destino, pela ordem de uso, e cria lotes novos em `toLocationId`. Ficam com os mesmos atributos, incluindo a abertura e a validade. Os dois movimentos são `transfer`.
- **Restringir:** com `lotId` e sem `qty`, transfere o lote inteiro; `fromLocationId` restringe a origem.
- **Por presença:** transfere os lotes inteiros: todos, os da origem ou o indicado.
- **Já no destino:** transferir um lote para onde ele já está dá `400 same_location`.

### Acertar o inventário

Diz-se quanto há, e não quanto mudou. Os movimentos são `adjust`.
- **Do produto:** `qty` é o novo total, que pode ser 0.
  - Se baixar, tira a diferença pela ordem de uso, sem abrir nada.
  - Se subir, cria um lote com a diferença. Aceita `dueDate`, `locationId` e `note`, com os valores por omissão de comprar, mas não tem data de compra.
- **De um lote:** com `lotId`, `qty` é a nova quantidade desse lote. Serve também para reavivar um lote esgotado.
- **Por presença:** leva `present` em vez de `qty`. Sem lote indicado, `false` põe a 0 todos os lotes e `true` cria um lote, se ainda não houver nenhum.
- **Sem mudança:** se o stock já for esse, a resposta é `400 no_change`.

### Editar um lote

`PUT /stock/lots/{id}` substitui a validade, a data de compra, a loja, o código e a nota. Um campo em falta fica vazio.
- **O que não muda aqui:** a quantidade muda só por operações, a localização ao transferir e a abertura ao abrir.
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
- **Lotes:** cria um lote por item com produto, como numa compra. Leva a loja da lista do item, o código lido e o preço do item, e um item sem quantidade conta como uma embalagem.
- **Texto livre:** os itens sem produto ficam na lista, e a resposta traz os ids deles em `pendingItemIds`.
- **Nada para aplicar:** sem itens riscados com produto, a resposta é `400 nothing_to_apply`.

## "Hoje"

As validades, as datas de compra e as de abertura usam a data no fuso da casa: a variável `TIME_ZONE`, que por omissão é `Europe/Lisbon` (ver o [README](../README.md#configuração-do-servidor)). Nos testes, o relógio é fixo.

## Erros

| Código | Estado | Quando |
|---|---|---|
| `not_enough_stock` | 409 | os lotes não chegam para a quantidade pedida |
| `lot_already_opened` | 409 | abrir um lote que já está aberto |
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
