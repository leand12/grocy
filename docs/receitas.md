# Receitas

A API das receitas cobre as receitas, os ingredientes, as categorias, a disponibilidade no stock e cozinhar.
As tabelas e as regras dos ingredientes (`stock_rule`, q.b., produtos por presença) estão no [modelo de dados](modelo-de-dados.md#receitas). Este documento descreve as rotas e as regras que o serviço aplica.

As receitas são só online: o telemóvel não as guarda (ver [Sincronização](modelo-de-dados.md#que-tabelas-o-telemóvel-guarda)).
O código está em `server/src/main/kotlin/…/recipes/`. Cozinhar é uma operação de stock e está no `StockService`.

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET /recipes` | Resumo das receitas (nome, porções, tempo, imagem, categoria e quantos ingredientes faltam), sem as arquivadas; `?includeArchived=true` mostra todas |
| `POST /recipes`, `GET/PUT/DELETE /recipes/{id}` | Uma receita, com os ingredientes |
| `PUT /recipes/{id}/archived` | Arquivar ou reativar (`{"archived": true}`) |
| `GET /recipes/{id}/availability?servings=N` | O que é preciso para N porções e se o stock chega |
| `GET/POST /recipe-categories`, `PUT/DELETE /recipe-categories/{id}` | As [categorias](#categorias): nome e ordem |
| `POST /recipes/{id}/cook` | Cozinhar: `{"servings": "2"}`, ou `{}` para as porções da receita |

**Respostas:**
- criar responde `201`, editar e arquivar `200`, e apagar `204`;
- cozinhar responde `201` com o batch, ou `200` se não havia nada a descontar.

## Receitas e ingredientes

- **Editar (`PUT`):** envia-se a receita inteira, com os ingredientes. Os ingredientes são substituídos todos, e os ids deles mudam; nada se refere a um ingrediente. Não há controlo de concorrência: fica a última gravação, como nos produtos.
- **Campos:**
  - o nome tem até 200 caracteres e é único sem distinguir maiúsculas (`409 duplicate`);
  - as instruções são em markdown;
  - o tempo de preparação é em minutos e não pode ser negativo;
  - as porções são positivas, com até 2 casas decimais (`400 invalid_servings`);
  - `categoryId` é a [categoria](#categorias) da receita, ou NULL; uma que não existe dá `400 invalid_reference`.
- **Ingredientes:** a ordem da lista é a `sort_order`. Cada um tem o produto, a quantidade, a unidade, a secção ("Massa", "Molho"), uma nota e a `stockRule` (`consume`, `check` ou `ignore`; por omissão, `consume`).
- **Quantidades:** `qty` vem na unidade `unitId`, ou na unidade base sem ela, e é guardada na base, como no [stock](stock.md#quantidades). A unidade tem de converter para o produto (`400 unit_not_convertible`) e serve só para mostrar.
- **q.b.:** sem `qty`, o ingrediente é q.b. e não tem unidade (`400 invalid_quantity`).
- **Genérico ou específico:** o produto de um ingrediente pode ser um pai ("Arroz", aceita qualquer arroz) ou uma variedade ("Arroz › Arbóreo", só esse). A unidade converte também pelas conversões do pai (ver [Variedades](catalogo.md#variedades)).
- **Produtos:** um produto com ingredientes não se apaga (arquiva-se). A dimensão dele fica bloqueada, e as unidades dos ingredientes contam como unidades em uso (ver [catálogo](catalogo.md#produtos)).
- **Arquivar** esconde a receita da lista sem perder nada. **Apagar** só funciona numa receita que não esteja no plano (`409 recipe_in_use`). Os batches de quem a cozinhou ficam no histórico, com `recipeId` a NULL.

## Categorias

As categorias das receitas arrumam a lista das Receitas em secções ("Sopas", "Peixe", "Sobremesas"), como os capítulos de um livro de receitas.
- **Uma lista simples,** com nome e ordem, como as refeições do dia, e não uma árvore como as dos produtos: o nome é único sem distinguir maiúsculas (`409 duplicate`), e a ordem é a das secções.
- **Uma por receita, ou nenhuma** (`categoryId`). As receitas sem categoria ficam no fim, em "Sem categoria".
- **Apagar** uma categoria deixa as receitas dela sem categoria (a FK é `SET NULL`). Não se perde nenhuma receita.
- **Só online,** como as receitas: o pull não as traz.

**Decisões:**
- **Uma categoria por receita, e não etiquetas:** uma receita fica num só sítio, por isso a lista tem secções, com o cabeçalho fixo, como a Despensa e a Lista. Com etiquetas, uma receita com duas aparecia em duas secções, e cada receita pedia mais escolhas. Os cortes que atravessam as categorias e que mais se usam ("tens tudo", "rápidas") já saem dos dados, sem ninguém os escrever: são filtros da lista (ver [fluxos.md](fluxos.md#5-cozinhar-uma-receita)).
- **Uma tabela própria, e não as categorias dos produtos:** essas são as secções da loja ("Laticínios", "Mercearia"), em árvore, e misturadas com "Sobremesas" baralhavam os menus dos dois lados.
- **"Categoria", e não "secção":** a secção já é a parte de uma receita a que pertence um ingrediente ("Massa", "Molho"), no mesmo formulário. A lista mostra uma secção por categoria, como a Despensa mostra uma por categoria raiz.

## Escalar

Para N porções, cada quantidade passa a `qty × N ÷ porções da receita`, arredondada às milésimas e sem vírgula flutuante (`Quantity.scale` no módulo `shared`). Por exemplo, 250 g de farinha numas panquecas para 4 pessoas dão 125 g para 2.

## Disponibilidade

A disponibilidade e o desconto ao cozinhar usam a mesma [seleção de lotes](conservacao.md#operações-e-seleção-automática) da lista. O inventário físico continua a incluir os lotes por verificar ou fora do limite.

`GET /recipes/{id}/availability?servings=N` (por omissão, as porções da receita) devolve `allAvailable` e, por ingrediente, `needed` (escalado; NULL se for q.b.), `inStock` (NULL num produto por presença) e `enough`:

| Ingrediente | Chega se |
|---|---|
| `consume` com quantidade, de um produto por quantidade | o stock do produto cobre a soma de todos os ingredientes desse produto |
| `check`, q.b., ou de um produto por presença | há stock do produto |
| `ignore` | chega sempre |

O mesmo produto pode aparecer em duas secções (manteiga na massa e no recheio). As quantidades somam-se, por isso as duas linhas dizem que não chega se o total não chegar.

**Variedades:** o stock de um ingrediente com um pai é o da família; o de uma variedade é só o dela. Se a receita pedir o pai e uma variedade da mesma família ("Arroz" e "Arroz › Arbóreo"), a variedade é servida primeiro e o pai fica com o que sobra, como no [o que falta](lista-de-compras.md#o-que-falta): o `inStock` do pai já é esse resto. Num ingrediente com um pai, a resposta traz também `varieties`: os produtos da família com stock e quanto há de cada um, pela ordem de uso, para a app mostrar de onde vai tirar.

**Na lista:** cada receita do `GET /recipes` traz `missing`, quantos ingredientes não chegam para as porções dela, com as mesmas regras. É o que a lista de receitas mostra ("tens tudo", "faltam 2"), num só pedido e sem abrir cada uma. As regras ficam só no servidor: a app pede a disponibilidade outra vez quando se mudam as porções.

## Cozinhar

`POST /recipes/{id}/cook` cria um batch de stock com `recipe_id`, que aparece no histórico e se desfaz como os outros (ver [Desfazer](stock.md#desfazer)).
- **O que se desconta:** só os ingredientes `consume` com quantidade, de produtos por quantidade, escalados e somados por produto. `check`, `ignore`, q.b. e produtos por presença não descontam: o tomilho nunca se desconta, mas a quantidade continua visível para quem cozinha.
- **De que lotes:** pela [ordem de uso](stock.md#ordem-de-uso), com movimentos `consume`. Num ingrediente com um pai, dos lotes da família. A embalagem começada de um lote fechado fica aberta, como ao consumir (ver [Lotes abertos](stock.md#lotes-abertos)).
- **Escolher a variedade:** `{"servings": "2", "choices": {"<id do pai>": "<id da variedade>"}}` faz o pai tirar só dos lotes dessa variedade: o arroz basmati que está aberto, em vez do agulha que expira primeiro. Um produto fora da família dá `400 not_in_family`. A receita não guarda a escolha.
- **Stock que não chega:** desconta o que há e a resposta diz o que faltava, em `missing`: `[{productId, needed, missing}]`, na unidade base. Se se cozinhou, é porque havia: o stock é que estava errado, e a app pode sugerir acertar o inventário.
- **Nada a descontar:** se não houver nada a descontar (uma salada só com `check`, ou nenhum dos produtos em stock), não se cria batch: a resposta é `200` com `batch` a NULL, e `missing` diz o que faltava. Para uma refeição do plano, o batch cria-se sempre, mesmo sem movimentos, porque é ele que a marca como feita.
- **Para uma refeição do plano:** com `{"servings", "mealDate", "slotId"}`, o batch fica ligado a essa refeição, que passa a estar feita (ver [Refeições feitas](plano.md#refeições-feitas)).

## Erros

| Código | Estado | Quando |
|---|---|---|
| `invalid_servings` | 400 | porções que não são positivas, com mais de 2 casas decimais ou acima de 9999,99 |
| `invalid_meal` | 400 | só `mealDate` ou só `slotId`, ao cozinhar |
| `recipe_not_planned` | 400 | cozinhar para uma refeição que não tem esta receita no plano |
| `meal_already_done` | 409 | cozinhar para uma refeição que já foi feita; a mensagem diz por quem |
| `recipe_in_use` | 409 | apagar uma receita que está no plano |
| `not_in_family` | 400 | escolher, ao cozinhar, uma variedade que não é da família do ingrediente |
| `recipe_not_found` | 404 | a receita não existe |
| `recipe_category_not_found` | 404 | a categoria não existe, ao editá-la ou apagá-la |

Os erros genéricos (`duplicate`, `invalid_reference`, `invalid_quantity`, `unit_not_convertible`, `invalid_value`, `invalid_name`…) são os do [catálogo](catalogo.md#erros).

## Fica para depois

- **Cozinhar a partir do plano** liga o "Cozinhei" à refeição, que fica feita (ver [Refeições feitas](plano.md#refeições-feitas)).
- **Sub-receitas:** também fora da v1.
