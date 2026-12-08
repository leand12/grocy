# Plano: hierarquia do catálogo

Plano de trabalho da branch `hierarquia`. As decisões estão nos docs (`modelo-de-dados.md` nas secções Categorias, Variedades e Valores herdados, `catalogo.md`, `stock.md`, `receitas.md`, `lista-de-compras.md`, `fluxos.md` e `clientes.md`). Este ficheiro diz só a ordem e onde se mexe, e apaga-se antes do merge.

Cada fase acaba com `nix develop -c ./gradlew build` verde e um commit.

**Sem retrocompatibilidade:** a base do servidor vai ser apagada e a do telemóvel também (versão 3 do Room). A V6 não converte dados.

## Fase 1: painel do lote (só cliente)

Não depende do modelo novo; usa `PUT /stock/lots/{id}` e o `lotId` que já existem.

- `client/…/stock/ProductScreen.kt` e `ProductViewModel.kt`:
  - tocar num lote abre um painel com as ações da ficha (gastar, abrir, deitar fora, mudar de sítio, acertar) só sobre esse lote;
  - "Editar": validade, data de compra, loja, marca (os códigos do produto) e nota.
- `client-data/…/Stock.kt`: expor a edição do lote (já existe `Api.updateLot`, usado pelo `PutAway`).
- Strings em `composeResources`.
- Sem reclassificar ainda (fase 5).

## Fase 2: esquema (V6)

`server/src/main/resources/db/migration/V6__hierarquia_do_catalogo.sql`:
- `CREATE TYPE lot_event AS ENUM ('purchase', 'open')`.
- `category`:
  - `parent_id uuid REFERENCES category` (RESTRICT), `CHECK (parent_id <> id)`, índice;
  - `due_kind due_kind`, `dimension unit_dimension`, `display_unit_id uuid REFERENCES unit`, `stock_mode stock_mode`;
  - `CHECK (display_unit_id IS NULL OR dimension IS NOT NULL)`.
- `product`:
  - `default_location_id`, `default_due_days`, `default_due_days_after_open` e o `due_kind` obrigatório ficam até à fase 4. Tirá-los já partia a compilação do servidor (o jOOQ deixava de os gerar) e os produtos que os testes inserem por SQL. A V6 ainda não foi para produção, por isso a fase 4 edita-a;
  - `parent_id uuid`, `is_root` e `parent_is_root` geradas, `UNIQUE (id, is_root, dimension, stock_mode)` e a FK `(parent_id, parent_is_root, dimension, stock_mode)`, sem ação (NO ACTION);
  - `CHECK (parent_id IS NULL OR category_id IS NULL)`, índice em `parent_id`.
- `due_rule (id, product_id, category_id, event, days, created_at, updated_at, version)` e `location_rule (…, location_id)`:
  - donos com `ON DELETE CASCADE`, `location_id` com `ON DELETE CASCADE`;
  - `CHECK (num_nonnulls(product_id, category_id) = 1)`, `CHECK (days >= 0)`;
  - `UNIQUE (product_id, event)`, `UNIQUE (category_id, event)`, índices nos donos e em `location_id`;
  - `CALL sync_enable('due_rule')` e `CALL sync_enable('location_rule')`.

`SchemaTest`, um teste por regra nova:
- uma variedade de uma variedade é recusada; um pai com variedades não passa a variedade;
- uma variedade com outra dimensão ou outro `stock_mode` é recusada; mudar a família num só `UPDATE` passa;
- apagar um pai com variedades é recusado (o serviço solta-as primeiro);
- uma variedade com categoria é recusada;
- uma categoria pai de si própria é recusada; apagar uma categoria com filhas é recusado;
- uma regra sem dono, ou com dois, é recusada; duas regras do mesmo dono e evento também;
- apagar o produto, a categoria ou a localização apaga as regras e deixa tombstones;
- `display_unit_id` sem `dimension` numa categoria é recusado.

## Fase 3: `shared`

Só o que acrescenta: os tipos novos e o `Inherited.kt`. Mudar o `ProductDto` e o `ProductInput` parte o servidor e os clientes, por isso vai na fase 4, com eles.

- `catalog/CatalogDtos.kt`:
  - `ProductDto`: `parentId`, `dueKind` anulável, sem os três campos antigos;
  - `ProductInput`: `parentId`, `dueKind`, `dueRules`, `locationRules`;
  - `ProductDetailDto`: as regras do produto;
  - `CategoryDto` e `CategoryInput` (o `NamedItemDto` fica para localizações e lojas);
  - `DueRuleDto`, `LocationRuleDto` (com `id`, `productId`, `categoryId`, `event`) e as entradas das regras.
- `sync/`: `categories` com o tipo novo, `dueRules` e `locationRules`.
- `stock/StockDtos.kt`: `LotInput.productId`.
- `recipes/RecipeDtos.kt`: `CookInput.choices` e `varieties` na disponibilidade.
- Novo `catalog/Inherited.kt`:
  - a vista do catálogo (produtos, categorias, regras) e a cadeia variedade → pai → categoria → categorias de cima → sistema;
  - `dueDays(product, event)`, `location(product, event)` e `dueKind(product)`, que devolvem o valor e a origem;
  - a família (`topOf`, `familyOf`) e as conversões com as do pai (para o `UnitConverter`).
- Testes em `commonTest`: herda, sem valor, exceção, categoria de cima, sistema, e a conversão do pai que a variedade não sobrepõe.

## Fase 4: servidor, catálogo e sync

- V6: `DROP` de `default_location_id`, `default_due_days` e `default_due_days_after_open`, e o `due_kind` anulável e sem `DEFAULT`. A semente dos testes passa a usar as regras.
- Os DTOs do produto mudam, e os clientes adaptam-se o mínimo para compilar (o formulário e o `IdentifySheet` a sério ficam para a fase 8).
- `catalog/NamedLists.kt`: as categorias saem para um serviço próprio, com:
  - o pai e os ciclos (`category_cycle`);
  - as sugestões (`invalid_value`) e as regras (`invalid_rule`);
  - apagar, que passa as filhas e os produtos para a categoria de cima.
- `ProductService.kt` e `ProductMapping.kt`:
  - `parentId` (`invalid_parent`) e `categoryId` numa variedade (`invalid_category`);
  - `dimension_locked` e `stock_mode_locked` com variedades;
  - escrever as regras (upsert por evento e apagar as que deixaram de vir);
  - apagar um pai solta as variedades com a categoria dele.
- `Conversions.kt`: o conversor junta as conversões do pai; `unit_in_use` conta as variedades que usam a conversão do pai.
- `sync/SyncService.kt`: categorias, `dueRules` e `locationRules` no pull.
- Testes: `CatalogTest` e `SyncTest`.

## Fase 5: servidor, stock

- `stock/StockService.kt`:
  - `newLot` com as regras `purchase` efetivas (comprar, aplicar a lista, acertar para cima);
  - abrir com a validade e a localização das regras `open`; a abertura automática ao consumir quando há uma regra `open`;
  - um pai tira dos lotes da família (`lotsInUse`, `lotId` da família); comprar num pai cria o lote no pai;
  - bloquear o topo da família (`lockProducts`), também em cozinhar e aplicar;
  - `editLot` com `productId` (`not_in_family`), a validar o código do produto novo e a bloquear o topo;
  - `preferredBarcode` com o mais comprado da família num pai.
- Testes: `StockTest`.

## Fase 6: servidor, receitas e o que falta

- `recipes/RecipeService.kt`:
  - disponibilidade com a família e as variedades primeiro, e `varieties`;
  - cozinhar a tirar da família e com `choices`.
- `shopping/Missing.kt`:
  - duas passagens (primeiro as variedades, depois os pais com o que sobra);
  - os itens das variedades cobrem os pais;
  - o arredondamento pelo código preferido.
- `shopping/Changes.kt`: a unidade de um item converte também pelas conversões do pai.
- Testes: `RecipeTest`, `MissingTest` e `ShoppingTest`.

## Fase 7: clientes, dados

- `client-data/…/RoomRowStore.kt`: `VERSION = 3`, `FIRST_MIGRATED = 3`, o esquema 3 em `client-data/schemas`, e o `HouseMigrationsTest` a partir da 3.
- `House.kt`: as categorias novas, as regras, a família e as conversões com as do pai.
- `Pantry.kt`:
  - a ordem de uso da família e os totais de um pai;
  - "Falta em casa" com a família;
  - o código preferido da família.
- `Api.kt`, `Catalog.kt` e `CatalogEditor.kt`: categorias, produtos com regras, reclassificar o lote e `choices`.
- `ClientTest`: o pull com as regras, comprar com valores herdados e a primeira utilização com a base nova.

## Fase 8: clientes, ecrãs

- **Painel do lote:** reclassificar dentro da família.
- **Ficha:** a de um pai com os lotes da família; a de uma variedade com a ligação ao pai.
- **Despensa:** secções pela raiz, filtro por categoria (com tudo o que está por baixo), pesquisa nas categorias, e o pai numa linha que se abre.
- **Lista:** agrupar pela raiz; ler o código de uma variedade num item do pai.
- **Catálogo:**
  - as categorias em árvore e o formulário da categoria;
  - no produto, "Variedade de", a categoria com o caminho, os valores herdados com três estados e a origem, e as sugestões ao criar.
- **`IdentifySheet`:** a categoria ou o pai, e os valores herdados.
- **Receita:** escolher a variedade de um ingrediente genérico.
- **Erros:** `invalid_parent`, `invalid_category`, `invalid_rule`, `category_cycle` e `not_in_family`.

## Depois do merge

- Apagar a base do servidor no `ruojide` e fazer o deploy. Contigo, porque mexe no cluster.
- Instalar a app nova no telemóvel: a versão 3 apaga a base e pede para entrar outra vez.
