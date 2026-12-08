# Modelo de dados (v1)

Modelo do servidor (PostgreSQL 18). O esquema está em
[`V1__esquema_inicial.sql`](../server/src/main/resources/db/migration/V1__esquema_inicial.sql) e as unidades do sistema em
[`V2__unidades_do_sistema.sql`](../server/src/main/resources/db/migration/V2__unidades_do_sistema.sql); a [`V3__listas_offline.sql`](../server/src/main/resources/db/migration/V3__listas_offline.sql) acrescenta o `field_clock` às listas, e a [`V4__limpeza_dos_tombstones.sql`](../server/src/main/resources/db/migration/V4__limpeza_dos_tombstones.sql) o `purged_version`.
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

O mesmo padrão, com FKs compostas para `product_barcode (product_id, id)`, garante que o código favorito, o código de um lote e o código lido num item são todos do mesmo produto.

## Visão geral

```mermaid
erDiagram
    category ||--o{ product : agrupa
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

**Converter `q` na unidade `U` para a base do produto `P`** (código partilhado, corre no telemóvel e no servidor):
1. Se `U.dimension = P.dimension`, o resultado é `q × U.to_base`.
2. Senão, se existe `product_unit(P, U)`, o resultado é `q × base_qty / unit_qty`.
3. Senão, se `U` tem dimensão e existe `product_unit(P, B)`, em que `B` é a base dessa dimensão, faz-se `q × U.to_base` e depois o passo 2 com `B` (por exemplo, kg de ovos via g).
4. Caso contrário, a unidade não é oferecida para esse produto.

### Produtos e códigos de barras

- **`product`:** um produto genérico ("Leite meio-gordo").
  - `dimension` fixa a unidade base e não pode mudar depois de haver lotes, receitas ou listas (validado no serviço).
  - `stock_mode`:
    - `quantity`: conta-se quanto há;
    - `presence`: só interessa se há. Serve para temperos, sal ou pimenta: o lote não tem quantidade e cozinhar não desconta.
  - `min_stock` só se aplica a `quantity`; `keep_in_stock` ("manter sempre em casa") só a `presence`.
  - `due_kind`: `best_before` (consumir de preferência antes de) ou `use_by` (data limite).
- **`product_barcode`:** os vários códigos (marcas e embalagens) de um produto genérico.
  - Cada código é único na casa.
  - Tem a marca (`brand`), o conteúdo da embalagem em unidade base (`pack_qty`) e a imagem da embalagem.
- **`product.favorite_barcode_id`:** escolha opcional do utilizador. Se não estiver definido, o serviço usa o código mais comprado. Serve para:
  - a imagem do produto;
  - o arredondamento à embalagem;
  - o "item sem quantidade = 1 embalagem";
  - a marca e o preço mostrados na lista.
- **`product.image_id`:** imagem de produtos sem código (fruta). A imagem mostrada é a do produto, se existir; senão, a do código favorito ou do mais comprado.
- **`category`**, **`location`**, **`store`:** listas simples com `sort_order`. Os nomes são únicos sem distinguir maiúsculas.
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
- **A localização é opcional.** `opened_on` NULL quer dizer fechado.
- **Abrir ou transferir cria sempre um lote novo** (`source_lot_id` aponta para a origem). O original perde a quantidade correspondente. Assim, os atributos de um lote nunca mudam em operações de stock, e desfazer não precisa de valores antigos. O lote aberto fica com `due_date = min(validade, hoje + default_due_days_after_open)`.
- **Último preço** de um produto, código e loja: o lote mais recente com preço e sem `source_lot_id`, ou seja, uma compra e não o resultado de dividir um lote. O índice `stock_lot_last_price_idx` serve esta consulta. O telemóvel recebe os lotes, por isso também calcula o último preço offline.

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
- **O que já está na lista conta como coberto.**
- **Arredondamento:** sobe para embalagens inteiras do código favorito ou do mais comprado.

### Aplicar ao stock

1. O telemóvel envia a `outbox` e recebe as alterações.
2. Envia os ids e versões dos itens riscados que está a mostrar, de todas as listas. Se algum mudou entretanto, o servidor responde 409.
3. Numa transação, o servidor cria um `stock_batch` e, por cada item com produto:
   - cria um lote com a localização por omissão (opcional), validade = hoje + `default_due_days` (se definido), preço, código lido e a loja da lista do item;
   - grava um movimento `purchase` e preenche `applied_batch_id` no item.
4. **Sem quantidade:** o item conta como 1 embalagem do código lido; se não houver, do favorito; se não houver, 1 unidade de visualização.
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

- **Só para leitura:** `app_user`, `unit`, `category`, `location`, `store`, `product`, `product_unit`, `product_barcode` e `stock_lot`.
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

## Fora da v1

Sub-receitas, códigos de peso variável (prefixo 2, fruta e talho), tara, calorias, etiquetas, produtos-pai, congelar e descongelar (entra com uma migração que só acrescenta), desfazer edições de lotes e rotações em paralelo.
