# Modelo de dados (v1)

Modelo do servidor (PostgreSQL 18). O esquema está em
[`V1__esquema_inicial.sql`](../server/src/main/resources/db/migration/V1__esquema_inicial.sql) e as unidades do sistema em
[`V2__unidades_do_sistema.sql`](../server/src/main/resources/db/migration/V2__unidades_do_sistema.sql); a [`V3__listas_offline.sql`](../server/src/main/resources/db/migration/V3__listas_offline.sql) acrescenta o `field_clock` às listas, a [`V4__limpeza_dos_tombstones.sql`](../server/src/main/resources/db/migration/V4__limpeza_dos_tombstones.sql) o `purged_version`, e a [`V6__hierarquia_do_catalogo.sql`](../server/src/main/resources/db/migration/V6__hierarquia_do_catalogo.sql) a árvore das categorias, as variedades e as regras dos lotes, e a [`V7__armazenamento.sql`](../server/src/main/resources/db/migration/V7__armazenamento.sql) o [tipo de armazenamento](#armazenamento) das localizações e dos códigos, com a validade de cada um, e a [`V8__sem_codigo_favorito.sql`](../server/src/main/resources/db/migration/V8__sem_codigo_favorito.sql) tira o código favorito (ver [Produtos e códigos de barras](#produtos-e-códigos-de-barras)).
As colunas estão nas migrações. Aqui ficam o porquê e as regras.

Cada casa tem a sua instância da aplicação e a sua base de dados. Por isso não há `household_id`: tudo o que está numa base pertence a uma só casa.

## Convenções

- **Ids:** `uuid` com `DEFAULT uuidv7()`. Os itens da lista de compras criados offline trazem o id gerado no telemóvel.
- **Quantidades:** `numeric(14,3)`, sempre na unidade base da dimensão do produto (`g`, `ml` ou `un`). As conversões servem só para mostrar e introduzir valores.
- **Preços:** `numeric(10,2)` em euros. Um preço vem sempre com `price_per_qty`, a quantidade base a que se refere: 0,89 € por 1000 ml, ou 2,49 € por 1000 g na fruta a granel. Se `price_per_qty` for NULL, o preço é do lote ou da embalagem inteira. Num lote por quantidade, o serviço preenche-o sempre com a quantidade do lote, para o preço continuar certo quando o lote é dividido (ver [stock.md](stock.md#preços)).
- **Em Kotlin:** `Quantity` guarda milésimas num `Long` e `Money` guarda cêntimos num `Long`, porque o Kotlin multiplataforma não tem `BigDecimal`. No JSON vão como texto decimal (`"1500.000"`).
- **Datas:** `date` para validade, compra e abertura; `timestamptz` para eventos.
- **Apagar:** cada FK define o que acontece quando se apaga a linha referida.
  - `CASCADE` para partes de um todo: códigos de um produto, ingredientes de uma receita, tokens de um utilizador.
  - `RESTRICT` (o comportamento por omissão) para referências com histórico: lotes, receitas e plano.
  - `SET NULL` para referências opcionais: loja, localização, imagem, quem riscou.
- **Arquivar:** produtos e receitas em uso não se apagam, arquivam-se com `archived_at` (é o `products.active` do Grocy).
- **Enums** do PostgreSQL para conjuntos fechados (`stock_mode`, `movement_kind`…).
- **Triggers:** servem só para metadados (`version`, `updated_at`, tombstones). Não há lógica de negócio em triggers nem em vistas; os cálculos ficam no serviço Kotlin.

### Regras entre tabelas sem triggers

Duas regras que envolvem duas tabelas são garantidas por FKs compostas com `ON UPDATE CASCADE`:

| Regra | Como |
|---|---|
| Um lote de um produto `quantity` tem quantidade; um de um produto `presence` não tem (ou tem 0) | `stock_lot.stock_mode` copia `product.stock_mode` pela FK `(product_id, stock_mode)`, e um CHECK no lote valida a quantidade. Mudar o modo do produto com lotes incompatíveis falha. |
| `week_index` de uma entrada é menor que o `week_count` da rotação | `meal_rotation_entry.week_count` copia o da rotação pela FK `(rotation_id, week_count)`. Encolher um ciclo com entradas nas semanas que desaparecem falha. |

O mesmo padrão, com FKs compostas para `product_barcode (product_id, id)`, garante que o código de um lote e o código lido num item são do mesmo produto.

As [variedades](#variedades) usam uma variante, com duas colunas geradas e sem `ON UPDATE CASCADE`:
- `is_root` é `parent_id IS NULL`, e `parent_is_root` é `true` quando há pai (NULL quando não há);
- a FK `(parent_id, parent_is_root, dimension, stock_mode)` aponta para `product (id, is_root, dimension, stock_mode)`.

Assim, o pai nunca é uma variedade, um produto com variedades não passa a variedade, e a família tem sempre a mesma dimensão e o mesmo `stock_mode`. A FK verifica-se no fim de cada instrução, por isso um só `UPDATE` pode mudar a família inteira.

## Visão geral

```mermaid
erDiagram
    category ||--o{ category : contem
    category ||--o{ product : agrupa
    product ||--o{ product : "tem variedades"
    category ||--o{ due_rule : define
    product ||--o{ due_rule : define
    category ||--o{ location_rule : define
    product ||--o{ location_rule : define
    location ||--o{ location_rule : destino
    product ||--o{ product_unit : converte
    unit ||--o{ product_unit : usa
    product ||--o{ product_barcode : tem
    product ||--o{ stock_lot : tem
    location ||--o{ stock_lot : guarda
    store ||--o{ stock_lot : vendeu
    stock_batch ||--o{ stock_movement : agrupa
    stock_lot ||--o{ stock_movement : regista
    shopping_list ||--o{ shopping_list_item : contem
    product ||--o{ shopping_list_item : refere
    stock_batch ||--o{ shopping_list_item : aplicou
    recipe ||--o{ recipe_ingredient : tem
    product ||--o{ recipe_ingredient : usa
    meal_rotation ||--o{ meal_rotation_entry : tem
    meal_slot ||--o{ meal_rotation_entry : em
    meal_slot ||--o{ meal_override : em
    meal_override ||--o{ meal_override_entry : tem
    app_user ||--o{ auth_token : tem
```

## Utilizadores e acesso

- **`app_user`:** quem usa a casa. Todos têm as mesmas permissões.
- **`user_password`:** hash Argon2id, numa tabela separada para se poder acrescentar login externo (OIDC) sem mexer em `app_user`.
- **`auth_token`:** um por dispositivo (`device`, não expira, revoga-se) ou por sessão web (`web`, expira 30 dias depois do último uso). Só se guarda o SHA-256 do token.
- **`user_setting`** (por utilizador) e **`app_setting`** (da casa): pares chave/valor em `jsonb`. As chaves da casa e as rotas estão em [Definições da casa](clientes.md#definições-da-casa).

Apagar um utilizador apaga as suas credenciais, tokens e definições. No resto (quem riscou, quem fez um movimento) o utilizador passa a NULL.
No dia a dia, os utilizadores desativam-se (`disabled_at`) em vez de serem apagados.

O primeiro utilizador, as passwords, os tokens, o cookie e as rotas estão descritos em [autenticacao.md](autenticacao.md).

## Catálogo

### Unidades

- **`unit`:** dois tipos de unidade.
  - **Com dimensão:** convertem para a unidade base com `to_base` (kg = 1000 g, c. sopa = 15 ml). As do sistema (`is_system`) vêm da migração V2 e o cliente traduz-as pelo `code`.
  - **Sem dimensão:** unidades de embalagem (pacote, lata, dente), criadas pelos utilizadores. Só convertem através de `product_unit`.
- **`product_unit`:** conversões próprias de um produto, guardadas como razão para serem exatas. `unit_qty × unidade = base_qty × unidade base`: "1 pacote = 500 g", "60 g = 1 ovo".
  - Para unidades com dimensão, o serviço guarda sempre a conversão na base dessa dimensão: "1 chávena = 120 g" fica "250 ml = 120 g".
  - Assim há no máximo uma conversão por dimensão, e o passo 3 abaixo serve todas as unidades dessa dimensão.
  - Detalhe em [catalogo.md](catalogo.md#conversões).
- **Conversões de uma variedade:** são as dela e, para as unidades que ela não tem, as do pai. "1 un ≈ 150 g" na Batata serve para todas as batatas, e uma variedade pode ter a sua.

**Converter `q` na unidade `U` para a base do produto `P`** (código partilhado, corre no telemóvel e no servidor), com as conversões de `P` já juntas às do pai:
1. Se `U.dimension = P.dimension`, o resultado é `q × U.to_base`.
2. Senão, se existe `product_unit(P, U)`, o resultado é `q × base_qty / unit_qty`.
3. Senão, se `U` tem dimensão e existe `product_unit(P, B)`, em que `B` é a base dessa dimensão, faz-se `q × U.to_base` e depois o passo 2 com `B` (por exemplo, kg de ovos via g).
4. Caso contrário, a unidade não é oferecida para esse produto.

### Produtos e códigos de barras

- **`product`:** um produto genérico ("Leite meio-gordo").
  - `description` é uma nota em markdown, como as instruções das receitas ("depois de aberto, no frigorífico"). Aparece no fim da ficha do produto.
  - `dimension` fixa a unidade base e não pode mudar depois de haver lotes, receitas ou listas (validado no serviço).
  - `stock_mode`:
    - `quantity`: conta-se quanto há;
    - `presence`: só interessa se há. Serve para temperos, sal ou pimenta: o lote não tem quantidade e cozinhar não desconta.
  - `min_stock` só se aplica a `quantity`; `keep_in_stock` ("manter sempre em casa") só a `presence`.
  - `due_kind`: `best_before` (consumir de preferência antes de) ou `use_by` (data limite). NULL herda (ver [Valores herdados](#valores-herdados)).
  - `parent_id`: o produto de que este é uma variedade (ver [Variedades](#variedades)).
- **`product_barcode`:** os vários códigos (marcas e embalagens) de um produto genérico.
  - Cada código é único na casa.
  - Tem a marca (`brand`), o conteúdo da embalagem em unidade base (`pack_qty`) e a imagem da embalagem.
  - `storage`: como se arruma o que se compra com este código, como o saco de cebola picada, que vai para o congelador. NULL segue o produto (ver [Armazenamento](#armazenamento)).
- **O código preferido** é o último comprado entre os códigos do produto: o do lote comprado mais recente, sem `source_lot_id`, como no último preço (ver [Lotes](#lotes-stock_lot)). Conta a data de compra e, no mesmo dia, o lote registado depois; um lote sem data vem depois dos outros. Se nenhum foi comprado, é o mais antigo. Um pai sem códigos seus usa os da família. Serve para:
  - a imagem do produto;
  - o arredondamento à embalagem;
  - o "item sem quantidade = 1 embalagem";
  - a marca e o preço mostrados na lista.
- **Porque não um favorito:** havia um `favorite_barcode_id`, escolhido no formulário, e sem ele valia o mais comprado. Mas o "Comprar" da ficha comprava a embalagem do preferido sem dizer qual, e cada compra assim contava para o mais comprado: depois de mudar de marca, o preferido continuava a ser o antigo. Agora comprar na ficha escolhe a embalagem (ver [fluxos.md](fluxos.md#3-ler-um-código)), os lotes dizem a marca que se comprou de facto, e o último comprado acerta logo na compra seguinte. Só erra quando se alterna entre marcas, e aí nenhuma regra acertava.
- **`product.image_id`:** imagem de produtos sem código (fruta). A imagem mostrada é a do produto, se existir; senão, a do código preferido.
- **`location`**, **`store`:** listas simples com `sort_order`. Os nomes são únicos sem distinguir maiúsculas. A loja é a origem de um lote, por isso também serve para o que não se compra: "Horta da avó". A localização tem também o tipo de armazenamento (`storage`, ver [Armazenamento](#armazenamento)).

### Categorias

- **`category`:** uma árvore, com `parent_id` (NULL numa raiz) e quantos níveis forem precisos: Legumes e vegetais → Tubérculos.
  - `sort_order` ordena os irmãos. Os nomes são únicos na casa toda, sem distinguir maiúsculas.
  - Não há ciclos: o CHECK impede que uma categoria seja pai de si própria, e o serviço recusa os ciclos maiores.
- **Para que serve:**
  - **arrumar:** a lista de compras e a Despensa agrupam pela categoria raiz, que costuma ser a secção da loja. As que a app sugere numa casa nova são as secções da loja (ver [As categorias sugeridas](fluxos.md#as-categorias-sugeridas));
  - **valores por omissão:** os produtos herdam dela a validade, a localização e o `due_kind` (ver [Valores herdados](#valores-herdados));
  - **sugestões:** `dimension`, `display_unit_id` e `stock_mode` preenchem o formulário de um produto novo. Só se copiam ao criar, porque dão significado às quantidades guardadas. Valem as da categoria mais próxima que as tiver.
- **Apagar:** as subcategorias e os produtos passam para a categoria de cima (numa raiz, ficam sem categoria), e as regras da categoria vão com ela. A FK de `parent_id` é `RESTRICT`, para o serviço ter de os mudar primeiro.

### Variedades

Um produto pode ser uma variedade de outro: Batata → Batata branca, Batata roxa; Arroz → Arroz agulha, Arroz arbóreo.

| Situação | Como se vê |
|---|---|
| Simples | sem pai e sem variedades, que é o caso da maioria |
| Pai | tem variedades |
| Variedade | tem pai |

- **Nada é obrigatório.** Um produto passa a pai quando ganha a primeira variedade, e volta a simples quando fica sem nenhuma. Não há coluna para isto.
- **Um só nível,** como no Grocy. O pai e as variedades têm a mesma dimensão e o mesmo `stock_mode` (ver [Regras entre tabelas](#regras-entre-tabelas-sem-triggers)).
- **Uma variedade não tem categoria:** usa a do pai (`CHECK (parent_id IS NULL OR category_id IS NULL)`).
- **O pai também pode ter lotes e códigos:** a batata da horta, de variedade desconhecida, fica no próprio "Batata". Não é preciso um produto "Batata (outras)".
- **A família:** o pai e as variedades. Quem pede o pai aceita a família toda; quem pede uma variedade só aceita essa.

| Onde | Com o pai | Com uma variedade |
|---|---|---|
| Ingrediente, entrada do plano | conta e desconta a família, pela ordem de uso | só a variedade |
| `min_stock`, `keep_in_stock` | contam a família | só a variedade |
| Operações de stock | tiram dos lotes da família; comprar cria um lote no pai | só a variedade |
| Item da lista | ler o código de uma variedade passa o item para ela | só a variedade |

- **Reclassificar um lote:** "afinal era roxa". Editar o lote muda-o para outro produto da família. Como a dimensão é a mesma, a quantidade não muda de significado.
- **Apagar o pai:** as variedades passam a produtos simples e guardam como seu o que herdavam dele: a categoria, as conversões que não tinham, as regras e o tipo de validade. Assim, nenhuma unidade deixa de converter, e a validade fica a mesma. O resto é como apagar qualquer produto.
- **Porque não a categoria como ingrediente:** um ingrediente genérico precisa do que um produto tem: a dimensão, as conversões ("1 batata ≈ 150 g"), o stock mínimo, o item na lista e um sítio para o stock sem variedade. Uma categoria com tudo isto seria um produto com vários níveis.

### Valores herdados

A validade, a localização e o `due_kind` herdam-se ao vivo: mudar a categoria muda todos os produtos que não têm um valor seu. Os lotes que já estão em casa mantêm a validade com que entraram; a herança só muda o que acontece daí para a frente.

**Cadeia:** variedade → pai → categoria → categorias de cima → sistema. Vale o primeiro nível que define o valor.

**Eventos:** cada regra é de um evento, e os dois tipos de regra têm eventos diferentes.

- **`due_rule`:** `(product_id ou category_id, event, days)`, com `event` do tipo `due_event`: os dias de um lote fechado em cada [tipo de armazenamento](#armazenamento) (`ambient`, `fridge` e `freezer`) e os dias depois de aberto (`open`).
  - Sem linha, herda.
  - Uma linha com `days` NULL quer dizer "sem validade": o sal numa categoria com 365 dias.
  - Como os dias dão a validade de um lote está em [Armazenamento](#armazenamento) (ao entrar em casa e ao mudar de tipo) e em [Lotes](#lotes-stock_lot) (ao abrir).
- **`location_rule`:** `(product_id ou category_id, event, location_id)`, com `event` do tipo `lot_event`: `purchase` (onde se guarda, ao comprar, aplicar a lista ou acertar para cima) e `open` (para onde vai depois de aberto).
  - Sem linha, herda.
  - Uma linha com `location_id` NULL quer dizer "sem localização" na compra, e "fica onde está" ao abrir.
  - A lata de atum: `purchase` → Despensa, `open` → Frigorífico.
  - A cebola: `purchase` → Despensa, no pai, para todas as variedades, com 30 dias em `ambient` e 180 em `freezer`.
  - Apagar uma localização apaga as regras que a usam (`CASCADE`), por isso esses produtos voltam a herdar.
- **Em cada regra,** exatamente um dono (`num_nonnulls(product_id, category_id) = 1`) e no máximo uma linha por dono e evento. As regras vão com o dono quando ele é apagado.
- **`due_kind`:** é uma coluna do produto e da categoria. NULL herda.
- **O sistema:** sem validade em nenhum tipo de armazenamento, a validade fica como está ao abrir, sem localização ao comprar, fica onde está ao abrir, e `best_before`.

O cálculo está no módulo `shared`, e corre igual no servidor e nos clientes. Devolve o valor e de onde veio, para a app mostrar "herdado de Tubérculos" ao lado do campo. Porque tabelas de regras e não colunas: os três estados (herda, sem valor, um valor) ficam sem flags nem valores especiais, e um evento novo é só um valor novo no enum.
- **`image`:** só os metadados. O ficheiro fica no volume em `images/{id}` e o código acede-lhe por uma interface, para mais tarde se poder mudar para S3. As rotas e as regras estão em [imagens.md](imagens.md).

## Stock

As rotas e as regras das operações estão em [stock.md](stock.md).

### Lotes (`stock_lot`)

| `qty` | Significado |
|---|---|
| `> 0` | quantidade em unidade base (só `quantity`) |
| `0` | esgotado |
| `NULL` | "há", quantidade desconhecida (só `presence`) |

- Os lotes **nunca são apagados**, exceto ao desfazer o batch que os criou. Um lote esgotado fica com `qty = 0` e serve de histórico, incluindo o de preços.
- **A localização é opcional.** `opened_on` NULL quer dizer fechado. Congelado ou não, é o sítio que o diz (ver [Armazenamento](#armazenamento)).
- **Abrir ou transferir cria sempre um lote novo** (`source_lot_id` aponta para a origem). O original perde a quantidade correspondente. Assim, os atributos de um lote nunca mudam em operações de stock, e desfazer não precisa de valores antigos. O lote aberto fica com `due_date = min(validade, hoje + dias)` e com a localização das [regras](#valores-herdados) `open` do produto; num congelador, abrir só marca a abertura.
- **O produto de um lote** só muda dentro da família, ao [reclassificar](#variedades). Não é uma operação de stock, como as outras edições de um lote.
- **Último preço** de um produto, código e loja: o lote mais recente com preço e sem `source_lot_id`, ou seja, uma compra e não o resultado de dividir um lote. O índice `stock_lot_last_price_idx` serve esta consulta. O telemóvel recebe os lotes, por isso também calcula o último preço offline.

### Armazenamento

Cada localização tem um tipo de armazenamento (`location.storage`): `ambient` (a despensa, um armário), `fridge` (o frigorífico) ou `freezer` (o congelador). Por omissão, `ambient`.

- **O estado de um lote é o sítio onde está.** Um lote num congelador está congelado, e tirá-lo de lá é descongelá-lo. Um lote sem localização conta como `ambient`. O lote não tem coluna de estado, por isso não pode haver um lote "congelado" na despensa.
- **Porque não uma variedade:** a cebola que se congela em casa continua a ser "Cebola", e as receitas e o que falta contam-na. As variedades ficam para o que distingue o alimento (branca e roxa), e as regras ficam no pai, para todas.
- **Porque não uma coluna no lote:** foi a primeira ideia, como `opened_on`, com congelar e descongelar como operações à parte. Mas o que se muda para o congelador congela, e o que sai descongela: com o estado separado do sítio, um lote ficava facilmente com o estado errado, e a validade com ele. O frigorífico também conta, porque a validade na despensa, no frigorífico e no congelador é diferente. O Grocy também marca uma localização como congelador.
- **Independente de aberto:** um saco aberto pode estar no congelador.
- **Os dias:** as regras de validade (`due_rule`) têm um evento por tipo de armazenamento (`ambient`, `fridge` e `freezer`). São dias fixos, como nas tabelas de segurança alimentar ("frigorífico: 7 dias", "congelador: 6 meses"), e não se para a contagem. Parar obrigava a guardar os dias que faltam.
- **A validade de um lote** segue o tipo de armazenamento:

  | Quando | Validade |
  |---|---|
  | entra em casa (comprar, aplicar a lista, acertar para cima) | hoje + os dias do tipo do sítio onde fica |
  | entra num congelador | hoje + os dias de congelador, mesmo que seja depois da que tinha: congelar alarga a validade |
  | sai de um congelador | `min(validade, hoje + os dias do tipo para onde vai)`: descongelado dura o que dura o fresco nesse sítio |
  | muda entre `ambient` e `fridge` | fica igual: é raro, e corrige-se no lote |

  Sem regra para esse tipo, ou com ela a "sem validade", a validade fica como está (ao entrar em casa, sem validade). A validade proposta pode sempre mudar-se.
- **O que já vem congelado:** é o código que diz como se arruma (`product_barcode.storage`, NULL segue o produto). Na "Cebola branca", a rede de 4 cebolas fica a NULL e vai para a despensa, e o saco de 400 g de cebola picada é `freezer`. Ao comprar, um código com tipo vai para o sítio da regra `purchase` do produto, se for desse tipo, ou senão para o sítio desse tipo. Se a casa não tiver nenhum, segue o produto.
- **O sítio de um tipo:** o primeiro desse tipo pela ordem das localizações (`sort_order`, e depois o nome). É para onde vai o que um código manda para esse tipo.
- **As unidades:** a dimensão é do produto e não do lote. Uma família com cebolas à unidade e sacos ao peso fica em g, com `1 un ≈ 150 g` no pai (ver [Unidades](#unidades)), e os códigos com `pack_qty` 600 e 400.
- **Cozinhado não é um estado:** o cheesecake e as bolachas caseiras são produtos, cada um com as suas regras (ver [Fora da v1](#fora-da-v1)).

As operações estão em [stock.md](stock.md#transferir).

### Movimentos (`stock_batch`, `stock_movement`)

É o equivalente ao `stock_log` do Grocy.
- **`stock_batch`:** uma ação do utilizador (aplicar lista, cozinhar uma receita, abrir, transferir, acertar o inventário, deitar fora). Desfaz-se de uma vez, e `undone_at` regista quando. Ao cozinhar para uma refeição do plano, `meal_date` e `meal_slot_id` dizem qual, e a refeição fica feita enquanto o batch não for desfeito: no máximo um por refeição (índice único parcial). Uma refeição do dia apagada deixa `meal_slot_id` a NULL; a data fica, e só a refeição implica a data (ver [Refeições feitas](plano.md#refeições-feitas)).
- **`stock_movement`:** uma variação num lote, com `qty_before` e `qty_after`.

Para **desfazer** um batch, percorrem-se os movimentos por ordem inversa de `id`. Em cada um, se `lot.qty` ainda é `qty_after`, volta a `qty_before`. Se alguém já mexeu no lote, o desfazer é recusado.

Os lotes que o batch criou são apagados, com os seus movimentos. Uma compra desfeita não pode ficar como um lote a 0: apareceria no histórico como comprada e consumida, e contaria para o último preço, que o telemóvel calcula só a partir dos lotes. O critério está em [stock.md](stock.md#desfazer).

Diferenças em relação ao Grocy:
- **Dados do lote:** o Grocy copia-os (validade, preço, loja) para cada linha do histórico porque apaga o lote. Aqui o lote fica guardado e o movimento só tem a variação.
- **Agrupar:** o `transaction_id` passa a ser `stock_batch`, uma tabela com FK. O `correlation_id` deixa de ser preciso.
- **Edições:** não se registam alterações de validade ou de outros atributos. Se fizer falta, acrescenta-se mais tarde um tipo `edit` com antes e depois.

## Lista de compras

- **`shopping_list`:** pode haver várias listas, normalmente uma por loja. Quando a lista é aplicada, essa loja (`store_id`) fica nos lotes. Também se criam, mudam e apagam offline, com o seu `field_clock`.
- **`shopping_list_item`:** escreve-se offline, tal como as listas.
  - **Conteúdo:** ou um produto (com quantidade em unidade base e a unidade em que foi escrita), ou texto livre (`free_text`). Nunca os dois.
  - **Ao riscar:** `in_cart` e `carted_at` andam juntos, e opcionalmente regista-se o código lido (a marca) e o preço.
  - **Mover:** mudar `list_id` move o item para outra lista, por exemplo quando o produto não existe na primeira loja.
  - **`source = 'auto'`:** o item foi gerado pelo cálculo do que falta. Há no máximo um item automático por produto, considerando todas as listas, para que mover um item não o duplique. Se o utilizador editar um item automático, ele passa a `manual`.
  - **`applied_batch_id`:** o item já foi aplicado ao stock. Fica escondido da lista e, ao desfazer o batch, volta a aparecer. Os itens aplicados são apagados ao fim de 7 dias.
  - **`field_clock`:** o HLC da última alteração de cada grupo de campos (ver [Grupos de campos](lista-de-compras.md#grupos-de-campos)).

### O que falta

Os pormenores do cálculo e da rota estão em [O que falta](lista-de-compras.md#o-que-falta).

Calcula-se no servidor quando se carrega em "Atualizar com o que falta", e o resultado cria ou atualiza os itens `auto`.
- **Horizonte:** de hoje até à próxima ida às compras.
- **Necessidades:**
  - refeições do plano no horizonte, com os ingredientes multiplicados pelas porções;
  - stock mínimo (`min_stock`);
  - produtos `presence` com `keep_in_stock`.
- **Regra de cada ingrediente:**
  - `consume` conta;
  - `check` e os produtos `presence` contam como "precisa de haver";
  - `ignore` não conta.
  - Um ingrediente sem quantidade (q.b.) conta como `check`.
- **Stock utilizável:** os lotes são distribuídos pelas refeições por ordem de validade, e um lote que expira antes da refeição não conta. Assim reserva-se o stock já destinado a outras refeições.
- **Famílias:** o que pede uma variedade é servido primeiro, só com os lotes dela; o que pede o pai fica com o que sobra da família.
- **O que já está na lista conta como coberto.** Um item de uma variedade também cobre o que pede o pai.
- **Arredondamento:** sobe para embalagens inteiras do código preferido.

### Aplicar ao stock

1. O telemóvel envia a `outbox` e recebe as alterações.
2. Envia os ids e versões dos itens riscados que está a mostrar, de todas as listas. Se algum mudou entretanto, o servidor responde 409.
3. Numa transação, o servidor cria um `stock_batch` e, por cada item com produto:
   - cria um lote com a validade e a localização das [regras](#valores-herdados) `purchase` do produto (podem não ter nenhuma), o preço, o código lido e a loja da lista do item;
   - grava um movimento `purchase` e preenche `applied_batch_id` no item.
4. **Sem quantidade:** o item conta como 1 embalagem do código lido; se não houver, do preferido; se não houver, 1 unidade de visualização.
5. **Texto livre:** os itens em texto livre ficam na lista, assinalados, até serem associados a um produto.

## Receitas

As rotas, escalar as porções e cozinhar estão em [receitas.md](receitas.md).

- **`recipe`:** instruções em markdown e número de porções base.
- **`recipe_ingredient`:** quantidade em unidade base, ou NULL para q.b.; a unidade serve só para mostrar.
- **`stock_rule`** de cada ingrediente:
  - `consume`: conta para o que falta e desconta ao cozinhar;
  - `check`: só verifica se há; serve, por exemplo, para o azeite numa salada;
  - `ignore`: nem conta nem desconta; serve para uma decoração.
- Num produto `presence`, `consume` comporta-se como `check`. O tomilho, por exemplo, nunca é descontado, mas a quantidade continua visível para quem cozinha ("2 g").
- **Genérico ou específico:** um ingrediente com um pai ("Arroz") aceita qualquer produto da família; com uma variedade ("Arroz arbóreo"), só essa. A receita não muda quando entra no plano: escolhe-se a variedade ao cozinhar, se se quiser (ver [Variedades](#variedades)).

## Plano de refeições

As rotas, as células das rotações e o plano resolvido estão em [plano.md](plano.md).

- **`meal_slot`:** as refeições do dia (pequeno-almoço, almoço, lanche, jantar), configuráveis.
- **`meal_rotation`:** um ciclo de `week_count` semanas (1 a 8) que começa numa segunda-feira (`starts_on`, a semana A).
  - `ends_on` é exclusivo e pode ser NULL (sem fim).
  - Uma restrição `EXCLUDE` impede rotações com datas sobrepostas: só há uma ativa em cada data.
- **`meal_rotation_entry`:** semana (0 = A), dia ISO (1 = segunda), refeição e conteúdo.
- **`meal_override`:** uma alteração pontual de uma refeição numa data, com as suas entradas em `meal_override_entry`. Sem entradas, a refeição foi saltada (jantar fora).
- **Conteúdo de uma entrada** (`kind`):
  - `recipe` (com porções);
  - `product` (com quantidade);
  - `note`.

**Plano de uma data D, numa refeição:**
- se há uma alteração pontual para D e essa refeição, usam-se as suas entradas;
- senão, usa-se a rotação ativa em D, na semana `((D − starts_on) / 7) mod week_count` e no dia `isodow(D)`.

## Sincronização

As rotas, o formato das ops e as regras de conflito estão em [lista-de-compras.md](lista-de-compras.md).

### Que tabelas o telemóvel guarda

- **Só para leitura:** `app_user`, `unit`, `category`, `location`, `store`, `product`, `product_unit`, `product_barcode`, `due_rule`, `location_rule` e `stock_lot`. Com as regras, o telemóvel calcula os valores herdados sem rede.
- **Editáveis offline:** `shopping_list` e `shopping_list_item`.
- **Só online:** receitas, plano e movimentos.

### Peças no servidor

- **`sync_state`:** uma linha com o contador e com `purged_version`, a versão do tombstone mais recente que a limpeza já apagou.
- **`sync_txn_version()`:** atribui uma versão por transação. O `UPDATE` em `sync_state` bloqueia a linha até ao commit, por isso as escritas ficam em fila e as versões tornam-se visíveis pela ordem em que foram atribuídas. Se uma linha com a versão N está visível, todas as versões anteriores já estão confirmadas. Com 3–4 pessoas por casa, esta fila não se nota.
- **Trigger `sync_stamp`:** grava a versão e o `updated_at` em cada `INSERT` e `UPDATE`. Também é chamado nos `ON DELETE SET NULL` e `ON UPDATE CASCADE`.
- **Trigger `sync_record_delete`:** escreve em `sync_tombstone` cada linha apagada, incluindo as apagadas por cascata. A PK é o `entity_id` (os UUIDs não se repetem entre tabelas); `entity` diz ao telemóvel de que tabela apagar.
- **`applied_op`:** as operações já aplicadas, para que um reenvio não as repita.

### Fluxo

```
 Telemóvel (Room)                                    Servidor
 ────────────────                                    ────────
 [sem rede] riscar "leite"
   grava a linha + outbox: op#1 {op_id, item, campos, HLC}
                         ... a rede volta ...
   POST /sync/push [op#1…] ────────────────────────▶ numa transação, por cada op:
                                                       op_id já aplicado → ignora
                                                       item com tombstone → ignora (remover ganha)
                                                       por grupo de campos: HLC mais recente → aplica
                        ◀─────────────────────────── 200
   apaga as ops enviadas da outbox
   GET /sync?since=N ──────────────────────────────▶ num snapshot (REPEATABLE READ):
                                                       linhas e tombstones com version > N
                        ◀─────────────────────────── {head, linhas, apagados}
   numa transação do Room: grava, apaga,
   volta a aplicar o que resta na outbox, cursor = head
```

- **Quando:** ao abrir a app, ao puxar o ecrã para baixo, depois de cada alteração se houver rede, de tempos a tempos no ecrã da lista, e quando a rede volta (WorkManager).
- **Web:** escreve diretamente pela API, sempre com rede. O servidor marca o HLC e as regras de conflito são as mesmas.
- **Conflitos:** a última alteração ganha, grupo de campos a grupo de campos, segundo o `field_clock` da lista ou do item. Os campos que os CHECKs ligam (riscado e quando, produto ou texto livre) mudam juntos. Remover ganha a editar.
- **Sem leituras sujas:** o servidor só envia dados de transações confirmadas, lidos de um snapshot. O telemóvel aplica cada resposta numa transação, por isso nunca mostra meio estado. Offline os dados podem estar desatualizados, mas não sujos.
- **Limpeza:** os tombstones são apagados ao fim de 90 dias, e um telemóvel com o cursor anterior ao último apagado volta a descarregar tudo, sem perder a `outbox`. A limpeza apaga também os itens aplicados há mais de 7 dias (ver [Limpezas](lista-de-compras.md#limpezas)).

### HLC (Hybrid Logical Clock)

Cada carimbo é (hora em ms, contador, id do dispositivo). Ao criar uma alteração, o dispositivo usa o maior valor entre a sua hora e o maior carimbo que já viu; se empatar, soma 1 ao contador. Assim, uma alteração feita depois de ver outra ganha sempre a essa, mesmo que o relógio do telemóvel esteja atrasado.

## O que fica no serviço

Estas regras não ficam na base de dados porque dependem de cálculos ou de várias linhas:
- não deixar editar nem apagar unidades do sistema;
- não deixar mudar `product.dimension` depois de haver referências;
- `display_unit_id` e as unidades de ingredientes, entradas e itens têm de ser convertíveis para o produto;
- um `product_unit` não pode ser para uma unidade da mesma dimensão do produto (seria redundante), e numa unidade com dimensão fica na base dessa dimensão;
- as categorias não têm ciclos, e apagar uma passa as subcategorias e os produtos para a de cima;
- apagar um pai passa as variedades a simples, com o que herdavam dele;
- reclassificar um lote só dentro da família;
- desfazer batches, calcular o que falta, aplicar a lista e montar o plano de uma data.

As regras já implementadas estão em [catalogo.md](catalogo.md) (catálogo), [stock.md](stock.md) (operações de stock, desfazer e aplicar a lista), [lista-de-compras.md](lista-de-compras.md) (listas, itens, push e pull), [receitas.md](receitas.md) (receitas e cozinhar) e [plano.md](plano.md) (plano de refeições).

## Comparação com o Grocy

| Grocy | Aqui |
|---|---|
| Sem FKs; órfãos ao apagar receitas e utilizadores | FKs com regra explícita ao apagar; testado que não ficam órfãos |
| `cascade_userfield_removal` com bug | Não há campos personalizados |
| `api_keys` em claro | Só o SHA-256 do token |
| DECIMAL guardado como vírgula flutuante | `numeric` |
| Mudar `qu_id_stock` reescreve 6 tabelas | Unidade base fixa por dimensão |
| 4 unidades por produto (compra, stock, consumo, preço) | Base fixa + uma unidade de visualização |
| Lógica em 45 vistas e 57 triggers; tabelas `cache__*` | Serviço Kotlin; 29 triggers, só de metadados |
| Plano por data, com receitas internas `mealplan-*` | Rotação de N semanas + alterações pontuais |
| `stock_log` copia o lote; `transaction_id`/`correlation_id` sem FK | `stock_batch` + `stock_movement` com FK, lotes guardados |
| `product_barcodes.last_price` (por código) | Último preço por produto, código e loja, calculado a partir dos lotes |
| Ingrediente "só verificar se há" | `stock_rule = check`, ou `stock_mode = presence` no produto |
| Produtos-pai de um nível; o stock mínimo das variedades soma-se só com `cumulate_min_stock_amount_of_sub_products` | Variedades de um nível; quem pede o pai conta sempre a família |
| Grupos de produtos planos; a validade e a localização só no produto | Categorias em árvore, com a validade, a localização e o `due_kind` herdados ao vivo |
| Uma localização pode ser congelador; a validade depois de congelar e de descongelar fica no produto | Tipo de armazenamento na localização (despensa, frigorífico, congelador), com a validade de cada um; o código diz como se arruma |

## Fora da v1

Sub-receitas, códigos de peso variável (prefixo 2, fruta e talho), tara, calorias, etiquetas, desfazer edições de lotes e rotações em paralelo.

**A validade mais rica** entra com valores novos nos eventos, e as regras ficam como estão (o tipo de armazenamento já entrou assim, ver [Armazenamento](#armazenamento)):
- **cozinhar** (camarão cru, 1–2 dias; cozido, 3–4): um lote novo a partir do cru, como ao abrir, com as regras `cook`;
- **sobras:** uma receita que produz um produto ("Bolachas caseiras", "Refeições feitas"). As sobras são lotes desse produto, com as regras dele ou da categoria. As regras ficam no produto, e não na receita.
