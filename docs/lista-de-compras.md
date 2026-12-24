# Lista de compras e sincronização

A lista de compras é a única parte que funciona offline: no telemóvel, as listas e os itens escrevem-se sem rede e sincronizam-se depois. A web escreve diretamente pela API, com as mesmas regras de conflito.
As tabelas, o fluxo e o HLC estão no [modelo de dados](modelo-de-dados.md#sincronização). Este documento descreve as rotas, o protocolo e as regras que o serviço aplica.
Aplicar a lista ao stock está em [stock.md](stock.md#aplicar-a-lista).

O código está em `server/src/main/kotlin/…/shopping/` (listas, itens e regras de conflito) e `…/sync/` (pull e push). O HLC está no módulo `shared`.

## Rotas

Exigem todas token. A sincronização fica fora de `/api/v1`, porque é o protocolo dos telemóveis e não uma API de recursos.

| Rota | O que faz |
|---|---|
| `GET /sync?since=N` | O que mudou depois da versão N, em todas as tabelas que o telemóvel guarda |
| `POST /sync/push` | Aplica a outbox do telemóvel |
| `GET /api/v1/shopping-lists`, `POST`, `PATCH/DELETE /api/v1/shopping-lists/{id}` | Listas |
| `GET /api/v1/shopping-list-items`, `POST`, `PATCH/DELETE /api/v1/shopping-list-items/{id}` | Itens; o `GET` aceita `listId` e esconde os aplicados, a não ser com `includeApplied=true` |
| `POST /api/v1/shopping-lists/apply` | Aplicar a lista ao stock (ver [stock.md](stock.md#aplicar-a-lista)) |
| `POST /api/v1/shopping-lists/refresh` | "Atualizar com o que falta": recalcula os itens automáticos (ver [O que falta](#o-que-falta)) |

**Escrever pela web:**
- **Campos:** o corpo é um objeto JSON só com os campos que mudam. Um campo em falta não muda; um campo a `null` limpa-se.
- **PATCH, e não PUT:** um PUT completo levaria um HLC novo em todos os campos e desfazia, por exemplo, um "riscar" feito noutro telemóvel.
- **HLC:** o servidor gera um maior do que todos os que o registo já tem. A web ganha sempre ao que está guardado, mesmo que venha de um telemóvel com o relógio adiantado.
- **Respostas:** criar responde `201` com o registo, editar `200` e apagar `204`.

## Grupos de campos

Cada lista e cada item guardam em `field_clock` o HLC da última alteração de cada grupo de campos. Numa alteração, cada grupo mais recente do que o guardado é aplicado e os outros são ignorados. Assim, duas pessoas que mexem em grupos diferentes do mesmo item ficam as duas com a sua alteração.

Os campos que os CHECKs ligam mudam juntos, por isso o relógio é por grupo e não por coluna:

| Grupo | Campos | Notas |
|---|---|---|
| `list` | `listId` | Mover o item para outra lista |
| `content` | `productId`, `freeText` | Um dos dois, nunca os dois (`400 invalid_content`) |
| `qty` | `qty`, `unitId` | Quantidade na unidade base; `unitId` é a unidade em que foi escrita |
| `note` | `note` | |
| `cart` | `inCart` | `carted_at` é a hora do carimbo (quando se riscou no telemóvel, mesmo sem rede), e `carted_by` é quem enviou |
| `price` | `barcodeId`, `price`, `pricePerQty` | O código lido e o preço; `pricePerQty` só vem com `price` |

Nas listas, cada campo é um grupo: `name`, `store` (`storeId`) e `sortOrder`.

- **Grupos inteiros:** uma alteração traz sempre grupos inteiros. Um campo do grupo que falte fica a NULL.
- **Criar:** uma lista precisa de `name`; um item precisa de `list` e `content` (`400 incomplete`).
- **Variedades:** riscar um item de um pai com o código de uma variedade passa o item para ela. A app envia `content` e `price` na mesma op, com o mesmo HLC. É uma mudança de conteúdo como as outras, por isso um item automático passa a manual, e continua a cobrir o que o pai pede.
- **Arrumar depois de juntar:** grupos que vêm de alterações diferentes podem não fazer sentido juntos. O servidor:
  - tira a quantidade, a unidade e o código a um item sem produto;
  - põe a NULL um código de outro produto;
  - põe a NULL uma unidade que já não converte para o produto.
- **Itens automáticos:** mudar o conteúdo ou a quantidade passa um item `auto` a `manual`; riscar, mover, a nota e o preço não. Os clientes não criam itens automáticos.
- **Itens aplicados:** um item aplicado ao stock fica congelado. As alterações a ele são ignoradas, como num item apagado (aplicar ganha a editar), e na web dão `409 item_applied`. Só se pode apagar.
- **Remover ganha a editar:** apagar ganha sempre, seja qual for o HLC. Uma alteração a um registo apagado é ignorada, mesmo que o criasse outra vez, porque o servidor vê o tombstone.

## HLC

- **Formato:** `"<ms>:<contador>:<nó>"`, com a hora em 15 dígitos e o contador em 5, por exemplo `"001764417600000:00003:<nó>"`. Com largura fixa, comparar os textos dá a mesma ordem que comparar os carimbos, também numa consulta do Room.
- **O nó** é o id do token do dispositivo. O servidor não o confere: depois de um novo login, a outbox ainda traz o id antigo.
- **No código:** `Hlc` e `HlcClock` estão no módulo `shared`. O telemóvel regista com `observe` os carimbos que recebe no `fieldClock`, e `tick` dá a cada alteração um carimbo maior do que tudo o que já viu.
- **Relógio adiantado:** não há limite. Um telemóvel com a hora adiantada ganha os conflitos até a hora certa o alcançar; com NTP isso não deve acontecer.

## Push

`POST /sync/push` recebe `{"ops": [...]}`, pela ordem da outbox, e aplica-as numa só transação:

```json
{"opId": "…", "entity": "shopping_list_item", "id": "…", "hlc": "001764417600000:00000:…",
 "delete": false, "fields": {"inCart": true}}
```

- **`entity`:** `shopping_list` ou `shopping_list_item`. Uma lista e os itens dela criados offline vão no mesmo push, a lista primeiro.
- **Reenvios:** o `opId` fica em `applied_op`. Uma op que volte a chegar (a rede caiu antes da resposta) é ignorada.
- **Recusas:** uma op inválida (valor mal escrito, lista ou produto que já não existe, entidade que não se escreve offline) corre num savepoint e só ela é desfeita. Fica também em `applied_op`, por isso não volta a ser tentada. A resposta, `200`, traz as recusadas em `{"rejected": [{opId, code, message}]}`. O telemóvel tira da outbox todas as ops enviadas, e o pull seguinte repõe o estado do servidor.
- **Limite:** até 500 ops por pedido (`400 too_many_ops`).

## Pull

`GET /sync?since=N` lê tudo de um snapshot (`REPEATABLE READ`, só leitura) e responde:

```json
{"head": 42, "full": false, "users": [...], "units": [...], "categories": [...], "locations": [...],
 "stores": [...], "products": [...], "productUnits": [...], "barcodes": [...],
 "dueRules": [...], "locationRules": [...], "lots": [...],
 "shoppingLists": [...], "shoppingListItems": [...], "settings": {"dueSoonDays": 5},
 "deleted": [{"entity": "shopping_list_item", "id": "…"}]}
```

- **O que vem:** as linhas com versão maior do que N e os tombstones também com versão maior do que N. `head` é a versão do snapshot, e passa a ser o cursor do telemóvel.
- **As definições da casa** vêm sempre inteiras, porque não têm versão (ver [Definições da casa](clientes.md#definições-da-casa)).
- **Sem leituras sujas:** as versões ficam visíveis pela ordem em que foram dadas, por isso tudo o que tem versão até `head` já está no snapshot, e uma transação por confirmar não aparece.
- **`full: true`:** vem tudo, e `deleted` vem vazio. O telemóvel substitui o que tem e volta a aplicar a outbox por cima. Acontece:
  - com `since=0`;
  - com um cursor à frente do servidor, porque a base foi reposta de uma cópia;
  - com um cursor anterior a `purged_version`, porque a [limpeza](#limpezas) já apagou tombstones que o telemóvel não viu.
- **Formato das linhas:** o das rotas da API. As conversões dos produtos trazem também `id` e `productId`, as regras (`dueRules`, `locationRules`) trazem `id` e `productId` ou `categoryId`, e os itens e as listas trazem `version` e `fieldClock`. O telemóvel precisa da `version` para [aplicar a lista](stock.md#aplicar-a-lista).

## O que falta

`POST /api/v1/shopping-lists/refresh` com `{"listId": "…", "until": "2026-12-05"}` é o botão "Atualizar com o que falta". As regras gerais estão no [modelo de dados](modelo-de-dados.md#o-que-falta); aqui ficam os pormenores.

**Horizonte:** de hoje até `until`, inclusive (até 61 dias depois de hoje, `400 invalid_range`). Sem `until`, são os próximos 7 dias. A app pode sugerir o dia da próxima ida às compras.

**Necessidades, produto a produto:**
1. **Refeições:** as do [plano resolvido](plano.md#o-plano-de-uma-data) no horizonte, menos as [feitas](plano.md#refeições-feitas): já se cozinharam e o stock já as descontou. Numa receita, as quantidades escalam-se para as porções da entrada. Uma entrada de produto conta como `consume`. Os ingredientes `check` e q.b. só têm de haver; os `ignore` não contam.
2. As refeições, por ordem de data, usam os lotes elegíveis pela [ordem de uso](stock.md#ordem-de-uso). Verificam-se os limites do rótulo, as instruções em horas e as condições pendentes. Uma preferência ou um lembrete de qualidade ultrapassado, por si só, não cria uma compra. Para refeições futuras conta-se até ao fim do dia. Ver [conservação](conservacao.md).
3. **Tem de haver:** sem nenhum lote válido nesse dia, falta uma embalagem. Não reserva nada.
4. **Stock mínimo:** conta o que sobra depois das refeições, em lotes ainda válidos no último dia do horizonte. `keep_in_stock`: tem de haver um lote válido nesse dia. Os produtos arquivados não contam para o stock mínimo nem para `keep_in_stock`, mas contam se estiverem no plano.
5. **Produtos por presença:** só interessa se há. Falta se não houver nenhum lote válido quando é preciso, e o item automático não tem quantidade.
6. **O que a lista já cobre:** os itens do utilizador (manuais) e os automáticos que já estão no carrinho. Um item sem quantidade conta como uma embalagem (a do código lido; senão, a do [código preferido](modelo-de-dados.md#produtos-e-códigos-de-barras); senão, 1 unidade de visualização).
7. **Arredondar:** o que falta, menos o que está coberto, sobe para embalagens inteiras do código preferido. Sem embalagem conhecida, fica a quantidade exata.

**Famílias:** o que pede um pai (ingredientes, entradas do plano, `min_stock`, `keep_in_stock`) conta com a família inteira, e o que pede uma variedade só com ela.
- **Primeiro as variedades:** os passos 2 a 5 correm primeiro para as variedades, com os lotes delas. Depois correm para o pai, com os lotes dele e os que sobraram das variedades. Assim, o arroz arbóreo do risotto não é gasto pelo "Arroz" de outra refeição.
- **O que cobre:** um item de uma variedade cobre também o que o pai pede, com o que sobrar depois de cobrir a variedade. Um item do pai não cobre uma variedade.
- **O item automático** do que o pai pede é do pai, e escolhe-se a variedade na loja (ver [Grupos de campos](#grupos-de-campos)).

**Itens automáticos:**
- **Um por produto:** há no máximo um item automático por produto, em todas as listas. Um item novo vai para `listId`; um que já existe fica na lista para onde foi movido.
- **Como se escrevem:** pelas mesmas [regras de conflito](#grupos-de-campos), com um HLC do servidor. Ficam com a quantidade na unidade base e a unidade de visualização do produto, e continuam `auto`. Só se escreve o que mudou.
- **Os que já não são precisos:** um item automático que deixou de ser preciso, e não está no carrinho, é apagado.
- **Os que não se mexem:** um item automático no carrinho fica como está, e conta como coberto.
- **Editados pelo utilizador:** um item automático editado passou a manual e só conta como coberto.

**Resposta:** `{until, created, updated, deleted, lines}`. Há uma linha por produto que falta, com o item automático em `itemId`, se houver:
- **Por quantidade:** `missing` é o que o stock não cobre, `covered` o que a lista já cobre e `toBuy` o que fica no item automático, arredondado.
- **Por presença:** os três vêm a NULL. Sem `itemId`, a lista já o tem.

## Fila de escrita

Cada transação que escreve em tabelas sincronizadas fica com o bloqueio de `sync_state` até ao commit (ver [Peças no servidor](modelo-de-dados.md#peças-no-servidor)).
As transações que bloqueiam itens da lista (push, escritas da web, aplicar a lista, desfazer, atualizar com o que falta e a limpeza) entram nessa fila logo no início, antes de bloquear outras linhas. Assim, duas delas nunca ficam à espera uma da outra por ordens diferentes, o que daria um deadlock.

## Limpezas

O servidor corre uma limpeza ao arrancar e depois de 6 em 6 horas, numa corrotina do próprio Ktor (`Cleanup.kt`). Como há um pod por casa, não precisa de coordenação; se correr em dois pods durante um deploy, apagar duas vezes não faz mal. Cada limpeza escreve no log quantas linhas apagou.

| O que apaga | Quando | Porquê |
|---|---|---|
| Itens aplicados ao stock | o batch tem mais de 7 dias | Até lá, desfazer a compra devolve-os à lista; depois, desfazer só repõe os lotes |
| Tombstones | `deleted_at` com mais de 90 dias | Um telemóvel parado há mais tempo do que isso descarrega tudo |
| `applied_op` | `applied_at` com mais de 30 dias | Só serve para reconhecer um reenvio logo a seguir, quando a rede caiu antes da resposta |
| Tokens revogados ou expirados | na limpeza seguinte | Já não servem para nada; o `applied_op` deles vai em cascata |
| Imagens | quando nenhum produto, embalagem ou receita as usa | O ficheiro vai com elas; os ficheiros sem linha na base também se apagam (ver [imagens.md](imagens.md#onde-ficam-os-ficheiros)) |

- **Até onde se apagou:** `sync_state.purged_version` guarda a versão do tombstone mais recente que foi apagado. Um cursor anterior a ela pode ter perdido um apagamento, por isso o pull responde com `full: true`.
- **Uma só transação:** os tombstones são apagados e `purged_version` é gravada na mesma transação, por isso um pull vê os tombstones ou a versão nova, nunca só metade.
- **Fila de escrita:** apagar itens bloqueia-os, por isso a limpeza entra logo na [fila de escrita](#fila-de-escrita).

## Erros

| Código | Estado | Quando |
|---|---|---|
| `invalid_field` | 400 | campo desconhecido ou com o tipo errado |
| `invalid_content` | 400 | um item com produto e texto livre, ou sem nenhum dos dois |
| `incomplete` | 400 | criar sem os grupos obrigatórios |
| `item_applied` | 409 | editar pela web um item já aplicado ao stock |
| `too_many_ops` | 400 | mais de 500 ops num push |
| `invalid_entity`, `invalid_hlc` | 400 | só nas ops recusadas: entidade ou carimbo inválidos |
| `list_not_found`, `item_not_found` | 404 | a lista ou o item não existe (web) |

Os erros genéricos (`invalid_reference`, `invalid_quantity`, `invalid_price`, `invalid_name`, `invalid_id`…) são os do [catálogo](catalogo.md#erros) e do [stock](stock.md#erros). Num push, aparecem como `code` das ops recusadas.

## Fica para depois

- **Paginação do pull:** não há, porque os dados de uma casa são poucos.
- **A app:** o Room, a outbox e o WorkManager entram com o cliente Android.
