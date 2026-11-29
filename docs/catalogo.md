# Catálogo

A API do catálogo cobre os produtos, os códigos de barras, as unidades, as conversões, as categorias, as localizações e as lojas.
As tabelas e as regras de conversão estão no [modelo de dados](modelo-de-dados.md#catálogo). Este documento descreve as rotas e as regras que o serviço aplica por cima das restrições da base.

O código está em `server/src/main/kotlin/…/catalog/`. As quantidades e a conversão de unidades estão no módulo `shared` (ver [Quantidades](#quantidades)).

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET/POST /categories`, `PUT/DELETE /categories/{id}` | Categorias (agrupam a lista de compras) |
| `GET/POST /locations`, `PUT/DELETE /locations/{id}` | Localizações em casa |
| `GET/POST /stores`, `PUT/DELETE /stores/{id}` | Lojas |
| `GET/POST /units`, `PUT/DELETE /units/{id}` | Unidades; só as da casa se editam |
| `GET /products` | Produtos sem os arquivados; `?includeArchived=true` mostra todos |
| `POST /products`, `GET/PUT/DELETE /products/{id}` | Um produto; o `GET` traz também os códigos e as conversões |
| `PUT /products/{id}/archived` | Arquivar ou reativar (`{"archived": true}`) |
| `POST /products/{id}/barcodes`, `PUT/DELETE /products/{id}/barcodes/{barcodeId}` | Códigos de barras do produto |
| `GET /barcodes/{code}` | O produto e a embalagem de um código lido |
| `PUT/DELETE /products/{id}/units/{unitId}` | Conversão do produto para uma unidade |

**Respostas:**
- criar responde `201` com o recurso criado;
- editar responde `200` com o recurso atualizado;
- apagar responde `204`.

**Formato dos dados:**
- os ids são UUIDs em texto;
- os enums vão pelo valor da base de dados (`"mass"`, `"presence"`, `"best_before"`);
- as quantidades e os fatores vão como texto decimal.

## Quantidades

- **Sem vírgula flutuante:** as quantidades nunca passam por vírgula flutuante. O módulo `shared` (Kotlin Multiplatform) tem:
  - `Quantity`: 3 casas decimais, guardadas como um `Long` de milésimas, o mesmo que `numeric(14,3)`;
  - `Factor`: o `to_base` das unidades, com 6 casas decimais;
  - `UnitConverter`: as regras de conversão do modelo de dados.

  O mesmo código vai correr nos clientes; por agora o módulo só compila para a JVM.
- **No JSON:** são texto decimal, sem zeros à direita (`"1.5"`, `"2000"`).
  - Não se aceitam vírgulas, notação científica nem mais casas decimais do que a escala; nesses casos a resposta é `400 invalid_quantity`.
  - As quantidades do catálogo têm de ser positivas: `minStock`, `packQty`, `unitQty` e `baseQty`.
- **Unidade base:** todas as quantidades de um produto estão na unidade base da sua dimensão (g, ml ou un). `minStock: "2000"` num leite quer dizer 2000 ml.
- **Arredondamento:** cada passo de conversão arredonda às milésimas, com as metades a arredondar para longe do zero. Por exemplo, 1 kg de ovos com 60 g por ovo dá 16,667 ovos.

## Produtos

- **Editar (`PUT`):** envia-se o produto completo. Um campo que falte volta ao valor por omissão. Não há controlo de concorrência: se duas pessoas gravarem ao mesmo tempo, fica a última. Com 3–4 pessoas a editar na web, chega.
- **`displayUnitId`:** tem de converter para a base do produto, pelas [regras de conversão](modelo-de-dados.md#unidades). Num produto novo, isso só acontece com unidades da mesma dimensão; as outras precisam primeiro de uma conversão.
- **`dimension`:** fica bloqueada (`409 dimension_locked`) quando já há quantidades guardadas na unidade base atual, porque mudariam de significado. Contam:
  - lotes, mesmo esgotados;
  - conversões;
  - códigos com `packQty`;
  - ingredientes e itens de listas com quantidade;
  - entradas do plano.
- **`stockMode`:** só muda sem stock em casa (`409 stock_mode_locked`). Um lote esgotado (`qty = 0`) serve nos dois modos.
- **`minStock` e `keepInStock`:** `minStock` só existe em `quantity`, e `keepInStock` só em `presence` (`400 invalid_min_stock` e `400 invalid_keep_in_stock`).
- **`favoriteBarcodeId`:** tem de ser um código do próprio produto (`400 invalid_favorite_barcode`), por isso um produto novo ainda não o tem. Se o código for apagado, o produto fica sem favorito.
- **Arquivar:** esconde o produto da lista e da pesquisa, sem perder o histórico. Arquivar duas vezes mantém a data da primeira.
- **Apagar:** só funciona num produto sem lotes, receitas nem refeições (`409 product_in_use`); nesses casos, arquiva-se. Os códigos, as conversões e os itens de listas do produto são apagados com ele.

## Códigos de barras

- **Formato:** de 1 a 64 caracteres, sem espaços; os espaços à volta são retirados (`400 invalid_barcode`).
- **Únicos:** cada código pertence a um só produto da casa. O erro `409 barcode_taken` diz a que produto pertence.
- **Editar substitui todos os campos:** o código, a marca, a descrição e `packQty` (o conteúdo da embalagem, em unidade base).
- **Mudar de produto:** um código não muda de produto; apaga-se e cria-se no outro.
- **`GET /barcodes/{code}`:** é o que a app usa quando está online. Sem rede, procura o código nos dados guardados no telemóvel.

## Conversões

- **Criar ou substituir:** `PUT /products/{id}/units/{unitId}` com `{"unitQty": "1", "baseQty": "500"}` quer dizer "1 unidade = 500 da base do produto". Se a conversão já existir, é substituída.
- **Unidades com dimensão:** a conversão é guardada na unidade base dessa dimensão, e a resposta indica essa unidade.
  - "1 chávena = 120 g" de farinha fica "250 ml = 120 g", e assim serve para chávenas, colheres, ml e l.
  - "0,06 kg = 1 ovo" fica "60 g = 1 ovo".
  - O utilizador escreve na unidade em que pensa, e há no máximo uma conversão por dimensão.
  - Se a quantidade arredondar a zero na unidade base, a resposta é `400 invalid_quantity`.
- **Unidades de embalagem:** as que não têm dimensão (pacote, lata) guardam a conversão para elas próprias.
- **Redundantes:** uma conversão para uma unidade da mesma dimensão do produto é recusada (`400 redundant_conversion`): kg num produto em gramas já converte pelo fator.
- **Apagar:** `DELETE /products/{id}/units/{unitId}` apaga a conversão que serve essa unidade. Apagar pela chávena apaga a conversão de volume. É recusado (`409 unit_in_use`) se alguma unidade usada pelo produto deixar de converter. Contam:
  - a unidade de visualização;
  - as unidades dos ingredientes, dos itens de listas e das entradas do plano.

## Unidades da casa

- **Unidades do sistema:** as da migração V2 não se alteram nem se apagam (`403 system_unit`).
- **Dimensão e fator:** uma unidade da casa tem as duas coisas ou nenhuma (`400 invalid_value`). Sem nenhuma, é uma embalagem. O fator tem até 6 casas decimais.
- **O que se pode mudar:**
  - o nome, o plural, a abreviatura e o fator mudam sempre, porque as quantidades estão guardadas na unidade base;
  - a dimensão só muda se a unidade não estiver em uso (`409 unit_in_use`);
  - uma unidade em uso não se apaga (`409 in_use`).
- **Nomes únicos:** entre todas as unidades, incluindo as do sistema, sem distinguir maiúsculas.

## Categorias, localizações e lojas

- **Campos:** só nome (até 100 caracteres, único sem distinguir maiúsculas) e `sortOrder`.
- **Apagar:** deixa NULL onde a categoria, localização ou loja era usada (produtos, lotes, listas).

## Erros

São os mesmos do resto da API (`{code, message}`, ver [autenticação](autenticacao.md#erros)).

Os códigos específicos do catálogo estão nas secções acima. Se o serviço não validar algo antes e for a base de dados a recusar, a resposta é um destes erros genéricos:

| Código | Estado | Quando |
|---|---|---|
| `duplicate` | 409 | valor repetido onde tem de ser único (nomes) |
| `invalid_reference` | 400 | id de uma categoria, localização ou unidade que não existe |
| `in_use` | 409 | apagar algo que outras linhas referem |
| `invalid_value` | 400 | outra restrição da base |
| `invalid_name` | 400 | nome vazio ou demasiado longo |
| `invalid_id` | 400 | id que não é um UUID |
| `*_not_found` | 404 | `product_not_found`, `barcode_not_found`, `unit_not_found`, `conversion_not_found`, `category_not_found`… |

## Fica para depois

- **Imagens:** o envio de imagens fica para depois. `imageId` aparece nas respostas, mas ainda não se pode definir.
- **Open Food Facts:** a pesquisa de códigos desconhecidos também fica para depois.
- **Pesquisa e paginação no servidor:** não há, porque os produtos de uma casa são poucos e os clientes filtram do seu lado.
- **`Money`:** entra no módulo `shared` quando houver preços (lotes e listas).
