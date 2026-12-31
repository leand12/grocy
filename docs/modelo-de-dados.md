# Modelo de dados (v1)

Modelo do servidor (PostgreSQL 18). O esquema está em
[`V1__esquema_inicial.sql`](../server/src/main/resources/db/migration/V1__esquema_inicial.sql) e as unidades do sistema em
[`V2__unidades_do_sistema.sql`](../server/src/main/resources/db/migration/V2__unidades_do_sistema.sql); a [`V3__listas_offline.sql`](../server/src/main/resources/db/migration/V3__listas_offline.sql) acrescenta o `field_clock` às listas, a [`V4__limpeza_dos_tombstones.sql`](../server/src/main/resources/db/migration/V4__limpeza_dos_tombstones.sql) o `purged_version`, e a [`V6__hierarquia_do_catalogo.sql`](../server/src/main/resources/db/migration/V6__hierarquia_do_catalogo.sql) a árvore das categorias, as variedades e as regras dos lotes, e a [`V7__armazenamento.sql`](../server/src/main/resources/db/migration/V7__armazenamento.sql) o [tipo de armazenamento](#armazenamento) das localizações e dos códigos, com a validade de cada um, e a [`V8__sem_codigo_favorito.sql`](../server/src/main/resources/db/migration/V8__sem_codigo_favorito.sql) tira o código favorito (ver [Produtos e códigos de barras](#produtos-e-códigos-de-barras)).
A [V9](../server/src/main/resources/db/migration/V9__conservacao.sql) acrescenta os perfis de conservação no catálogo, os básicos e, no lote, o rótulo, os lembretes e os instantes. As colunas estão na migração. É só esquema: como ainda não há dados reais, os lotes que já existiam não se convertem, e uma base de desenvolvimento antiga recria-se. A [V10](../server/src/main/resources/db/migration/V10__sem_catalogo_anterior.sql) tira o catálogo anterior aos perfis: o `due_kind` do produto e da categoria, as regras das categorias, o `storage` dos códigos e o `legacy_on` dos lotes. Um produto sem pai passa a ter sempre perfil (ver [Valores herdados](#valores-herdados)). A [V11](../server/src/main/resources/db/migration/V11__sem_localizacoes.sql) tira as localizações: o lote guarda o sítio onde está, um de três, e saem a tabela `location` e as regras de localização (ver [Armazenamento](#armazenamento)). A [V12](../server/src/main/resources/db/migration/V12__descongelar_sem_confirmar.sql) tira a confirmação da descongelação: sai o `thawed_at` do lote, e o estado `thawing` deixa de existir. A [V13](../server/src/main/resources/db/migration/V13__lembrete_depois_de_descongelar.sql) acrescenta o `thaw_review_days`, o lembrete da casa de um lote descongelado sem instrução. A [V14](../server/src/main/resources/db/migration/V14__nomes_entre_irmaos.sql) torna o nome de um produto único só entre irmãos (ver [Variedades](#variedades)). A [V15](../server/src/main/resources/db/migration/V15__categorias_das_receitas.sql) acrescenta as categorias das receitas (ver [Receitas](#receitas)).

Cada casa tem a sua instância da aplicação e a sua base de dados. Por isso não há `household_id`: tudo o que está numa base pertence a uma só casa.

## Convenções

- **Ids:** `uuid` com `DEFAULT uuidv7()`. Os itens da lista de compras criados offline trazem o id gerado no telemóvel.
- **Quantidades:** `numeric(14,3)`, sempre na unidade base da dimensão do produto (`g`, `ml` ou `un`). As conversões servem só para mostrar e introduzir valores.
- **Preços:** `numeric(10,2)` em euros. Um preço vem sempre com `price_per_qty`, a quantidade base a que se refere: 0,89 € por 1000 ml, ou 2,49 € por 1000 g na fruta a granel. Se `price_per_qty` for NULL, o preço é do lote ou da embalagem inteira. Num lote por quantidade, o serviço preenche-o sempre com a quantidade do lote, para o preço continuar certo quando o lote é dividido (ver [stock.md](stock.md#preços)).
- **Em Kotlin:** `Quantity` guarda milésimas num `Long` e `Money` guarda cêntimos num `Long`, porque o Kotlin multiplataforma não tem `BigDecimal`. No JSON vão como texto decimal (`"1500.000"`).
- `date` guarda os dias civis da casa. `timestamptz` guarda os instantes dos eventos e do fim de instruções em horas.
- **Apagar:** cada FK define o que acontece quando se apaga a linha referida.
  - `CASCADE` para partes de um todo: códigos de um produto, ingredientes de uma receita, tokens de um utilizador.
  - `RESTRICT` (o comportamento por omissão) para referências com histórico: lotes, receitas e plano.
  - `SET NULL` para referências opcionais: loja, imagem, quem riscou, categoria de uma receita.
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
    product ||--o{ due_rule : define
    product ||--o{ product_unit : converte
    unit ||--o{ product_unit : usa
    product ||--o{ product_barcode : tem
    product ||--o{ stock_lot : tem
    store ||--o{ stock_lot : vendeu
    stock_batch ||--o{ stock_movement : agrupa
    stock_lot ||--o{ stock_movement : regista
    shopping_list ||--o{ shopping_list_item : contem
    product ||--o{ shopping_list_item : refere
    stock_batch ||--o{ shopping_list_item : aplicou
    recipe_category ||--o{ recipe : arruma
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
  - `name` é único entre irmãos, sem distinguir maiúsculas: entre os produtos sem pai, e dentro de cada família (ver [Variedades](#variedades)).
  - `description` é uma nota em markdown, como as instruções das receitas ("depois de aberto, no frigorífico"). Aparece no fim da ficha do produto.
  - `dimension` fixa a unidade base e não pode mudar depois de haver lotes, receitas ou listas (validado no serviço).
  - `stock_mode`:
    - `quantity`: conta-se quanto há;
    - `presence`: só interessa se há. Serve para temperos, sal ou pimenta: o lote não tem quantidade e cozinhar não desconta.
  - `min_stock` só se aplica a `quantity`; `keep_in_stock` ("manter sempre em casa") só a `presence`.
  - `profile_key` guarda o perfil do alimento. Um produto sem pai tem sempre um (`CHECK (parent_id IS NOT NULL OR profile_key IS NOT NULL)`); numa variedade, NULL segue o pai. Só o rótulo do lote confirma o tipo de uma data.
  - `basic_key` referencia [BasicFood](../shared/src/commonMain/kotlin/io/github/leand12/grocy/catalog/BasicFood.kt). A chave sobrevive a uma mudança de nome. As sugestões só se aplicam com o perfil original. Uma variedade que segue o pai beneficia das regras e dos valores originais dele. Ao apagar o pai, essa variedade guarda a referência juntamente com as regras.
  - `parent_id`: o produto de que este é uma variedade (ver [Variedades](#variedades)).
- **`product_barcode`:** os vários códigos (marcas e embalagens) de um produto genérico.
  - Cada código é único na casa.
  - Tem a marca (`brand`), o conteúdo da embalagem em unidade base (`pack_qty`) e a imagem da embalagem.
  - `profile_key` substitui o perfil inteiro. `after_open_hours` e `after_thaw_hours` são instruções específicas. `opening_qty` permite abrir uma unidade de um conjunto.
- **O código preferido** é o último comprado entre os códigos do produto: o do lote comprado mais recente, sem `source_lot_id`, como no último preço (ver [Lotes](#lotes-stock_lot)). Conta a data de compra e, no mesmo dia, o lote registado depois; um lote sem data vem depois dos outros. Se nenhum foi comprado, é o mais antigo. Um pai sem códigos seus usa os da família. Serve para:
  - a imagem do produto;
  - o arredondamento à embalagem;
  - o "item sem quantidade = 1 embalagem";
  - a marca e o preço mostrados na lista.
- **Porque não um favorito:** havia um `favorite_barcode_id`, escolhido no formulário, e sem ele valia o mais comprado. Mas o "Comprar" da ficha comprava a embalagem do preferido sem dizer qual, e cada compra assim contava para o mais comprado: depois de mudar de marca, o preferido continuava a ser o antigo. Agora comprar na ficha escolhe a embalagem (ver [fluxos.md](fluxos.md#3-ler-um-código)), os lotes dizem a marca que se comprou de facto, e o último comprado acerta logo na compra seguinte. Só erra quando se alterna entre marcas, e aí nenhuma regra acertava.
- **`product.image_id`:** imagem de produtos sem código (fruta). A imagem mostrada é a do produto, se existir; senão, a do código preferido.
- **`store`:** uma lista simples com `sort_order`. Os nomes são únicos sem distinguir maiúsculas. A loja é a origem de um lote, por isso também serve para o que não se compra: "Horta da avó".

### Categorias

- **`category`:** uma árvore, com `parent_id` (NULL numa raiz) e quantos níveis forem precisos: Legumes e vegetais → Tubérculos.
  - `sort_order` ordena os irmãos. Os nomes são únicos na casa toda, sem distinguir maiúsculas.
  - Não há ciclos: o CHECK impede que uma categoria seja pai de si própria, e o serviço recusa os ciclos maiores.
- **Para que serve:**
  - **arrumar:** a lista de compras e a Despensa agrupam pela categoria raiz, que costuma ser a secção da loja. As que a app sugere numa casa nova são as secções da loja (ver [As categorias sugeridas](fluxos.md#as-categorias-sugeridas));
  - a sugestão de perfil para novos produtos. A categoria não tem lembretes (ver [Valores herdados](#valores-herdados)).
  - **sugestões:** `dimension`, `display_unit_id` e `stock_mode` preenchem o formulário de um produto novo. Só se copiam ao criar, porque dão significado às quantidades guardadas. Valem as da categoria mais próxima que as tiver.
- **Apagar:** as subcategorias e os produtos passam para a categoria de cima (numa raiz, ficam sem categoria). A FK de `parent_id` é `RESTRICT`, para o serviço ter de os mudar primeiro.

### Variedades

Um produto pode ser uma variedade de outro: Batata → Branca, Roxa; Arroz → Agulha, Arbóreo.

| Situação | Como se vê |
|---|---|
| Simples | sem pai e sem variedades, que é o caso da maioria |
| Pai | tem variedades |
| Variedade | tem pai |

- **Nada é obrigatório.** Um produto passa a pai quando ganha a primeira variedade, e volta a simples quando fica sem nenhuma. Não há coluna para isto.
- **Um só nível,** como no Grocy. O pai e as variedades têm a mesma dimensão e o mesmo `stock_mode` (ver [Regras entre tabelas](#regras-entre-tabelas-sem-triggers)).
- **Uma variedade não tem categoria:** usa a do pai (`CHECK (parent_id IS NULL OR category_id IS NULL)`).
- **Uma variedade tem um nome curto:** só o que a distingue na família, "Roxa" e não "Batata roxa". Mostra-se sempre com a família antes, "Batata › Roxa", e numa frase junta-se, "batata roxa" (ver [Regras comuns](fluxos.md#regras-comuns)). Por isso o nome só é único entre irmãos (dois índices únicos parciais sobre `lower(name)`: um nos produtos sem pai, outro por `parent_id`). Pode haver "Licor › Café" ao lado do produto "Café", e "Preto" em "Feijão seco" e em "Feijão em conserva".
  - **Porque não o nome completo:** em português o que distingue fica muitas vezes a meio ("Feijão preto seco" em "Feijão seco"), e a família repetia-se em todo o lado: "Feijão seco › Feijão preto seco" nas linhas, e "Feijão preto seco, Feijão branco seco" no menu das variedades. Com o nome único na casa toda, como no Grocy, só se escrevia o nome completo quando o curto chocava com outro, e o catálogo ficava com uns de cada maneira.
  - **Que nome curto:** o que se lê bem depois de "›" e colado à família. "Em cápsula" em "Café expresso" dá "Café expresso › Em cápsula" e "café expresso em cápsula"; "Cápsula" só serve o primeiro. Quando não dá para os dois, ganha o "›", que é onde o nome mais aparece: "Licor › Café", embora numa frase fique "licor café".
  - **Não há duas regras:** a app não reconhece um nome completo, e não o esconde. Um "Leite meio-gordo" em "Leite" aparece "Leite › Leite meio-gordo", e quem o vê corrige. A convenção ensina-se ao escrever: o campo do nome de uma variedade tem a família antes.
- **O pai também pode ter lotes e códigos:** a batata da horta, de variedade desconhecida, fica no próprio "Batata". Não é preciso um produto "Batata (outras)".
- **A família:** o pai e as variedades. Quem pede o pai aceita a família toda; quem pede uma variedade só aceita essa.

| Onde | Com o pai | Com uma variedade |
|---|---|---|
| Ingrediente, entrada do plano | conta e desconta a família, pela ordem de uso | só a variedade |
| `min_stock`, `keep_in_stock` | contam a família | só a variedade |
| Operações de stock | tiram dos lotes da família; comprar cria um lote no pai | só a variedade |
| Item da lista | ler o código de uma variedade passa o item para ela | só a variedade |

- **Reclassificar um lote:** "afinal era roxa". Editar o lote muda-o para outro produto da família. Como a dimensão é a mesma, a quantidade não muda de significado.
- **Apagar o pai:** as variedades passam a produtos simples e guardam como seu o que herdavam dele: a categoria, as conversões que não tinham, o perfil e as regras. Assim, nenhuma unidade deixa de converter, e a conservação fica a mesma. O nome passa a levar o da família, como numa frase ("Roxa" fica "Batata roxa"), porque sozinho já não diz de quê e podia chocar com outro produto. O resto é como apagar qualquer produto.
- **Porque não a categoria como ingrediente:** um ingrediente genérico precisa do que um produto tem: a dimensão, as conversões ("1 batata ≈ 150 g"), o stock mínimo, o item na lista e um sítio para o stock sem variedade. Uma categoria com tudo isto seria um produto com vários níveis.

### Valores herdados

A categoria sugere um perfil na criação de um produto de raiz. A escolha copia-se uma vez. A variedade pode seguir o pai. Um perfil explícito no código substitui as sugestões do produto. Os perfis vivem em `shared` e o domínio `preservation_profile_key` valida as chaves.

As regras são de cada produto. Uma variedade sem perfil próprio procura também as do pai; com perfil próprio, fica só com as suas, mesmo quando não definem dias. As categorias não têm regras: até à V10 tinham, para os produtos sem perfil (ver [catálogo](catalogo.md#conservação)). A entrada de stock guarda o resultado. Alterar o catálogo não muda os lotes, mesmo que só sejam abertos mais tarde.

**Lembretes:** cada regra é de um evento.

- **`due_rule`:** `(product_id, event, days)`, com `event` do tipo `due_event`: os dias de um lote fechado em cada [sítio](#armazenamento) (`ambient`, `fridge` e `freezer`) e os dias depois de aberto (`open`).
  - Sem linha, usa a recomendação ativa do básico ou, numa variedade que segue o pai, a dele. As cinco sugestões opcionais começam desligadas.
  - Uma linha com `days` NULL desativa o lembrete. Zero indica o próprio dia.
  - O ponto de partida depende do acontecimento. Ver [conservação](conservacao.md).
- **Em cada regra,** o produto é obrigatório, e há no máximo uma linha por produto e evento. As regras vão com o produto quando ele é apagado.
- **Porque não há regras de sítio:** até à V11, cada produto podia preferir uma localização ao comprar e depois de aberto. Sem localizações, o perfil já diz o sítio (ver [Armazenamento](#armazenamento)).

O cálculo está no módulo `shared`, e corre igual no servidor e nos clientes. Devolve o valor e de onde veio, para a app mostrar "herdado de Batata" ao lado do campo. Porque tabelas de regras e não colunas: os três estados (herda, sem valor, um valor) ficam sem flags nem valores especiais, e um evento novo é só um valor novo no enum.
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
- `storage` é o [sítio](#armazenamento) onde o lote está, sempre um dos três. `opened_on` guarda o dia de abertura. `opening_unknown` marca um lote encontrado aberto sem data. `opened_at` só existe quando se conhece o instante.
- Abrir ou mudar de sítio cria um lote descendente ligado por `source_lot_id`. Só a quantidade afetada ganha os novos factos. Desfazer repõe o original sem voltar a ler as regras do catálogo.
- **O produto de um lote** só muda dentro da família, ao [reclassificar](#variedades). Não é uma operação de stock, como as outras edições de um lote.
- **Último preço** de um produto, código e loja: o lote mais recente com preço e sem `source_lot_id`, ou seja, uma compra e não o resultado de dividir um lote. O índice `stock_lot_last_price_idx` serve esta consulta. O telemóvel recebe os lotes, por isso também calcula o último preço offline.

### Armazenamento

Um lote está num de três sítios (`stock_lot.storage`, do tipo `storage_kind`): `ambient` (a Despensa: um armário, a fruteira), `fridge` (o Frigorífico) ou `freezer` (o Congelador). A casa não tem sítios seus: dois frigoríficos são o mesmo sítio, e quem quiser lembrar-se de que a carne está na arca da garagem escreve-o na nota do lote.

- **Porque não há localizações:** até à V11, a casa criava as suas localizações (Despensa, Despensa 2, Arca), cada uma com o tipo, e o lote apontava para uma. A app serve para o stock e para as datas, e só o tipo mudava alguma coisa nelas: o nome do sítio trazia formulários, preferências por produto e casos sem sítio compatível, para dizer à pessoa o que ela já sabe.
- **À entrada,** o sítio é o que o perfil pede (`required_storage`). Num perfil sem sítio («Definir no lote»), o pedido diz qual, e sem ele vale a Despensa. Um lote num sítio mais quente do que o pedido, ou no Congelador sem se ter congelado, fica por verificar; mais frio não faz mal (ver [conservação](conservacao.md#operações-e-seleção-automática)).
- **Mudar de sítio** é uma operação, com movimentos `transfer` (ver [stock.md](stock.md#mudar-de-sítio)): congelar, descongelar, pôr no frio ou tirar do frio.

- `label_date`, `label_kind` e `label_precision` guardam a data impressa. `date_skipped` diz que a pessoa dispensou a data, e com ela o lembrete.
- `purchase_review_days`, `open_review_days`, `freeze_review_days` e `thaw_review_days` são os dias dos lembretes copiados do catálogo à entrada; o último é o do Frigorífico, que conta da saída do Congelador quando a embalagem não tem instrução depois de descongelado; `open_storage`, para onde vai a parte aberta.
- `review_on` indica um lembrete. `instruction_until` indica o fim da instrução aplicável mais curta. `due_date` e `due_reason` projetam o próximo aviso. A [seleção automática](conservacao.md#operações-e-seleção-automática) verifica os limites independentemente da projeção.
- `priority_open_review` indica se, passado o dia de revisão da abertura, é necessária uma escolha manual. A data dessa revisão é independente de um eventual aviso de compra anterior. Uma instrução de abertura em horas tem prioridade.
- Comprar congelado conserva o rótulo ativo. Congelar em casa em condições confirmadas guarda `frozen_at` e desativa a data anterior sem a apagar.
- `thaw_started_at` indica a saída do Congelador, e a instrução após descongelação conta a partir daí, ou, sem ela, o lembrete do Frigorífico (ver [conservação](conservacao.md#operações-e-seleção-automática)). O prazo do produto fresco não volta. `preservation_issue` assinala condições pendentes ou impeditivas.
- **As unidades:** a dimensão é do produto e não do lote. Uma família com cebolas à unidade e sacos ao peso fica em g, com `1 un ≈ 150 g` no pai (ver [Unidades](#unidades)), e os códigos com `pack_qty` 600 e 400.
- **Cozinhado não é um estado:** o cheesecake e as bolachas caseiras são produtos, cada um com as suas regras (ver [Fora da v1](#fora-da-v1)).

As operações estão em [stock.md](stock.md#mudar-de-sítio).

### Movimentos (`stock_batch`, `stock_movement`)

É o equivalente ao `stock_log` do Grocy.
- **`stock_batch`:** uma ação do utilizador (aplicar lista, cozinhar uma receita, abrir, mudar de sítio, acertar o inventário, deitar fora). Desfaz-se de uma vez, e `undone_at` regista quando. Ao cozinhar para uma refeição do plano, `meal_date` e `meal_slot_id` dizem qual, e a refeição fica feita enquanto o batch não for desfeito: no máximo um por refeição (índice único parcial). Uma refeição do dia apagada deixa `meal_slot_id` a NULL; a data fica, e só a refeição implica a data (ver [Refeições feitas](plano.md#refeições-feitas)).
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
  - **`applied_batch_id`:** o item já foi arrumado, com ou sem lote (o texto livre não entra no stock). Fica escondido da lista e, ao desfazer o batch, volta a aparecer. Os itens aplicados são apagados ao fim de 7 dias.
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
- O stock utilizável é avaliado na data de cada refeição. Um aviso de qualidade ultrapassado pode continuar a contar. Ver [o que falta](lista-de-compras.md#o-que-falta).
- **Famílias:** o que pede uma variedade é servido primeiro, só com os lotes dela; o que pede o pai fica com o que sobra da família.
- **O que já está na lista conta como coberto.** Um item de uma variedade também cobre o que pede o pai.
- **Arredondamento:** sobe para embalagens inteiras do código preferido.

### Aplicar ao stock

1. O telemóvel envia a `outbox` e recebe as alterações.
2. Envia os ids e versões dos itens riscados que está a mostrar, de todas as listas. Se algum mudou entretanto, o servidor responde 409.
3. Numa transação, o servidor cria um `stock_batch` e, por cada item com produto:
   - cria um lote como na compra direta, com a embalagem indicada e as [condições de conservação](conservacao.md) resolvidas,
   - grava um movimento `purchase` e preenche `applied_batch_id` no item.
4. **Sem quantidade:** o item conta como 1 embalagem do código lido; se não houver, do preferido; se não houver, 1 unidade de visualização.
5. **Texto livre:** os itens em texto livre saem da lista sem entrar no stock: o servidor só lhes preenche `applied_batch_id`. Associar a um produto não é obrigatório, porque nem tudo o que se compra se quer no stock. A app avisa antes de arrumar.

## Receitas

As rotas, escalar as porções e cozinhar estão em [receitas.md](receitas.md).

- **`recipe`:** instruções em markdown, número de porções base e a categoria (`category_id`, opcional).
- **`recipe_category`:** as categorias das receitas, uma lista simples com nome (único sem distinguir maiúsculas) e ordem, como `meal_slot`. Apagar uma deixa as receitas dela sem categoria (`SET NULL`). Porque não são as categorias dos produtos, nem etiquetas, está em [receitas.md](receitas.md#categorias).
- **`recipe_ingredient`:** quantidade em unidade base, ou NULL para q.b.; a unidade serve só para mostrar.
- **`stock_rule`** de cada ingrediente:
  - `consume`: conta para o que falta e desconta ao cozinhar;
  - `check`: só verifica se há; serve, por exemplo, para o azeite numa salada;
  - `ignore`: nem conta nem desconta; serve para uma decoração.
- Num produto `presence`, `consume` comporta-se como `check`. O tomilho, por exemplo, nunca é descontado, mas a quantidade continua visível para quem cozinha ("2 g").
- **Genérico ou específico:** um ingrediente com um pai ("Arroz") aceita qualquer produto da família; com uma variedade ("Arroz › Arbóreo"), só essa. A receita não muda quando entra no plano: escolhe-se a variedade ao cozinhar, se se quiser (ver [Variedades](#variedades)).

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

- **Só para leitura:** `app_user`, `unit`, `category`, `store`, `product`, `product_unit`, `product_barcode`, `due_rule` e `stock_lot`. Com as regras, o telemóvel calcula os valores herdados sem rede.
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

- **Quando:** ao abrir a app, ao voltar a ela, ao puxar o ecrã para baixo, depois de cada alteração se houver rede, de tempos a tempos enquanto a lista está à vista, e quando a rede volta (WorkManager).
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
- apagar um pai passa as variedades a simples, com o que herdavam dele e o nome da família antes;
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
| Nome do produto único na casa toda, por isso um subproduto tem o nome completo | Nome único entre irmãos: uma variedade tem só o que a distingue e mostra-se com a família ("Licor › Café") |
| Grupos de produtos planos | Categorias em árvore e conservação definida por perfil |
| Localizações da casa, que podem ser congeladores | Três sítios fixos (Despensa, Frigorífico, Congelador), condições indicadas e acontecimentos do lote separados |

## Fora da v1

Sub-receitas, códigos de peso variável (prefixo 2, fruta e talho), tara, calorias, etiquetas, desfazer edições de lotes e rotações em paralelo.

A produção automática de lotes a partir das receitas fica para uma evolução futura. Por agora as sobras registam-se como produto próprio.
