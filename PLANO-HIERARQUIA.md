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

Só o que acrescenta. Os DTOs que mudam partem o servidor e os clientes, por isso vão nas fases que os usam.

- `catalog/CatalogDtos.kt`: `CategoryDto` e `CategoryInput`, `DueRuleDto` e `LocationRuleDto` (do pull, com `id`, `productId` ou `categoryId`), e as entradas `DueRuleInput` e `LocationRuleInput`.
- Novo `catalog/Inherited.kt`:
  - `CatalogTree`, montado com `ProductNode`, `CategoryNode` e as regras. A cadeia é variedade → pai → categoria → categorias de cima → sistema;
  - `dueDays`, `location` e `dueKind`, de um produto ou de uma categoria, devolvem o valor e a `Origin`;
  - `opensOnUse`, que diz se há uma regra `open` efetiva;
  - a família (`topOf`, `familyOf`, `servedBy`, `varietiesOf`), a categoria de uma variedade e a raiz;
  - `inheritConversions`, as conversões do pai que a variedade não tem.
- `CatalogTreeTest` em `commonTest`.

Ficam para depois:
- `ProductDto`, `ProductInput` e `ProductDetailDto` (`parentId`, `dueKind` anulável e as regras, sem os três campos antigos), e o pull com as categorias novas e as regras: fase 4.
- `LotInput.productId`: fase 5.
- `CookInput.choices` e `varieties` na disponibilidade: fase 6.

## Fase 4: servidor, catálogo e sync

- V6: sem `default_location_id`, `default_due_days` e `default_due_days_after_open`, e com o `due_kind` anulável e sem `DEFAULT`. A semente dos testes usa as regras.
- `shared`: `ProductDto`, `ProductInput` e `ProductDetailDto` com o `parentId`, o `dueKind` anulável e as regras; `CategoryDto` só com a linha e `CategoryDetailDto` com as regras; o pull com as categorias novas, `dueRules` e `locationRules`.
- `catalog/Rules.kt`: validar (`invalid_rule`), ler e gravar as regras (só o que mudou), e `catalogTree()`, que monta o `CatalogTree` a partir da base.
- `catalog/Categories.kt`: as categorias saem das listas com nome, com a de cima e os ciclos (`category_cycle`), as sugestões (`invalid_value`) e as regras. Apagar passa as filhas e os produtos para a de cima.
- `ProductService.kt` e `ProductMapping.kt`:
  - `parentId` (`invalid_parent`) e `categoryId` numa variedade (`invalid_category`);
  - `dimension_locked` e `stock_mode_locked` com variedades;
  - sair ou mudar de pai recusa-se se uma unidade em uso deixar de converter (`unit_in_use`);
  - apagar um pai solta as variedades, que guardam como seu o que herdavam (a categoria, as conversões, as regras e o tipo de validade).
- `Conversions.kt`: `conversionsOf` junta as conversões do pai; apagar uma conversão de um pai conta as variedades que a usam.
- O stock usa já as regras efetivas, porque as colunas antigas saíram: comprar, aplicar a lista e acertar para cima (`purchase`), abrir (`open`, com a localização), e a abertura automática ao consumir quando há uma regra `open` (`opensOnUse`). O `Ledger` monta o `CatalogTree` uma vez por batch.
- Clientes, o mínimo:
  - a `House` guarda as regras e tem o `tree`; o `FORMAT` passa a 2, por isso a casa guardada descarrega-se outra vez;
  - o `CatalogEditor` grava as categorias inteiras, mantendo o que o ecrã ainda não mostra;
  - o formulário do produto escreve as regras próprias a partir dos campos que tem, e mantém o pai e as outras regras;
  - a ficha, o "Hoje" e o produto novo de um código usam o `tree` e as regras.
- Testes: `CatalogTest` (as categorias, as regras do produto e as variedades), `StockTest` (as regras herdadas) e o `ClientTest`.

## Fase 5: servidor, stock

- `stock/StockService.kt`:
  - consumir, abrir, transferir e acertar sobre um pai tiram dos lotes da família (`servedBy`, `lotsInUse`), e o `lotId` pode ser de qualquer variedade; comprar num pai, ou acertar para cima, cria o lote no pai;
  - `lockFamilies` bloqueia o topo da família, também em cozinhar, aplicar e desfazer. Cozinhar ainda tira só dos lotes do próprio produto: a família e as escolhas entram na fase 6;
  - `editLot` com `productId` (`not_in_family`), a validar o código do produto novo e a bloquear o topo;
  - `preferredBarcode`: um pai sem códigos seus usa o mais comprado da família.
- `stock/StockDtos.kt`: `LotInput.productId`.
- Testes: `StockTest` (as operações sobre um pai e reclassificar um lote).

## Fase 6: servidor, receitas e o que falta

- `shared`: `CookInput.choices`, e `varieties` (`VarietyStockDto`) na disponibilidade.
- `recipes/RecipeService.kt`: a disponibilidade com a família. As variedades e os produtos simples ficam primeiro com o stock deles; um pai fica com o que sobra, e traz `varieties` pela ordem de uso.
- `stock/StockService.kt` (cozinhar): a mesma ordem; um pai tira da família, ou só da variedade de `choices` (`not_in_family`). Os lotes leem-se outra vez antes de cada desconto, porque gastar parte de uma embalagem pode abri-la num lote novo.
- `shopping/Missing.kt`: primeiro as variedades, depois os pais com os lotes que sobram da família; os itens das variedades cobrem os pais com o que sobra; o arredondamento usa o código preferido (com o da família, desde a fase 5).
- `shopping/Changes.kt`: nada a mudar, porque o `conversionsOf` já junta as conversões do pai (fase 4).
- Testes: `RecipeTest` (o risotto com arroz arbóreo e "qualquer arroz", com e sem escolha), `MissingTest` (as variedades primeiro, e a cobertura do pai) e `ShoppingTest` (o item do pai que passa para a variedade lida).

## Fase 7: clientes, dados

- Já na fase 4: a base do telemóvel na versão 3 (as anteriores apagam-se, com a outbox), e a `House` com as categorias, as regras e o `tree`.
- `Pantry.kt`: `lotsInUse` e `total` seguem a família, como o servidor, por isso a ficha de um pai e o "Falta em casa" contam-na; o código preferido de um pai sem códigos seus é o mais comprado da família, também nas imagens.
- `HouseUnits.kt`: o conversor de uma variedade junta as conversões do pai.
- `Recipes.kt`: cozinhar envia as `choices`. Reclassificar um lote já passa pelo `Stock.editLot`, com o `productId` do `LotInput`.
- Testes: `PantryTest` (a família de uma batata). O pull com as regras já estava no `ClientTest` (fase 4).

## Fase 8: clientes, ecrãs

Feita em seis partes, cada uma com o seu commit, e confirmada no browser numa base à parte (`servidor-hierarquia` no `.claude/launch.json`, base `casa_hierarquia`):
- **Ficha e painel do lote:** a ficha de um pai com os lotes da família e o nome de cada variedade; a de uma variedade liga ao pai; reclassificar no painel de edição do lote, com as marcas do produto escolhido.
- **Lista:** agrupar pela categoria raiz; ler o código de uma variedade risca o item do pai e passa-o para ela.
- **Despensa:** secções pela raiz, filtro por categoria de qualquer nível, pesquisa nas categorias e nas variedades, e o pai numa linha que se abre.
- **Receita:** num ingrediente genérico, de que variedade tira, e escolher outra (`choices`).
- **Catálogo:** as categorias em árvore e o formulário delas; no produto, "Variedade de", a categoria pelo caminho, os valores herdados com três estados e a origem, e as sugestões da categoria num produto novo.
- **Produto novo de um código:** a categoria ou o pai, e a localização e os dias a herdar.
- **Erros:** `invalid_parent`, `invalid_category`, `invalid_rule`, `category_cycle` e `not_in_family` em palavras.

Ficou de fora: no formulário de uma variedade, as conversões do pai não aparecem na lista das conversões (convertem, mas só se veem as próprias).

## Depois do merge

- Apagar a base do servidor no `ruojide` e fazer o deploy. Contigo, porque mexe no cluster.
- Instalar a app nova no telemóvel: a versão 3 apaga a base e pede para entrar outra vez.
