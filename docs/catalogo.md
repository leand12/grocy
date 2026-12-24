# Catálogo

A API do catálogo cobre os produtos, os códigos de barras, as unidades, as conversões, as categorias, as localizações e as lojas.
As tabelas e as regras de conversão estão no [modelo de dados](modelo-de-dados.md#catálogo). Este documento descreve as rotas e as regras que o serviço aplica por cima das restrições da base.

O código está em `server/src/main/kotlin/…/catalog/`. As quantidades e a conversão de unidades estão no módulo `shared` (ver [Quantidades](#quantidades)).

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET/POST /categories`, `PUT/DELETE /categories/{id}` | Categorias, em árvore, com as regras e as sugestões |
| `GET/POST /locations`, `PUT/DELETE /locations/{id}` | Localizações em casa |
| `GET/POST /stores`, `PUT/DELETE /stores/{id}` | Lojas |
| `GET/POST /units`, `PUT/DELETE /units/{id}` | Unidades; só as da casa se editam |
| `GET /products` | Produtos sem os arquivados; `?includeArchived=true` mostra todos |
| `POST /products`, `GET/PUT/DELETE /products/{id}` | Um produto; o `GET` traz também os códigos, as conversões e as regras |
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

  O servidor e os clientes usam o mesmo código.
- **No JSON:** são texto decimal, sem zeros à direita (`"1.5"`, `"2000"`).
  - Não se aceitam vírgulas, notação científica nem mais casas decimais do que a escala; nesses casos a resposta é `400 invalid_quantity`.
  - As quantidades `minStock`, `packQty`, `openingQty`, `unitQty` e `baseQty` têm de ser positivas.
- **Unidade base:** todas as quantidades de um produto estão na unidade base da sua dimensão (g, ml ou un). `minStock: "2000"` num leite quer dizer 2000 ml.
- **Arredondamento:** cada passo de conversão arredonda às milésimas, com as metades a arredondar para longe do zero. Por exemplo, 1 kg de ovos com 60 g por ovo dá 16,667 ovos.

## Produtos

- **Editar (`PUT`)** envia o produto completo. Um campo em falta volta ao valor por omissão, com a exceção dos [campos de conservação](#conservação). Se duas pessoas gravarem ao mesmo tempo, fica a última edição.
- **`displayUnitId`:** tem de converter para a base do produto, pelas [regras de conversão](modelo-de-dados.md#unidades). Num produto novo, isso só acontece com unidades da mesma dimensão; as outras precisam primeiro de uma conversão.
- **`dimension`:** fica bloqueada (`409 dimension_locked`) quando já há quantidades guardadas na unidade base atual, porque mudariam de significado. Contam:
  - lotes, mesmo esgotados;
  - conversões;
  - códigos com `packQty`;
  - ingredientes e itens de listas com quantidade;
  - entradas do plano;
  - variedades.
- **`stockMode`:** só muda sem stock em casa e sem variedades (`409 stock_mode_locked`). Um lote esgotado (`qty = 0`) serve nos dois modos.
- **`parentId`:** torna o produto uma [variedade](#variedades).
- **`categoryId`:** numa variedade tem de vir a NULL, porque usa a do pai (`400 invalid_category`).
- **`profileKey`** identifica o [perfil de conservação](#conservação). Os [valores herdados](#valores-herdados) continuam disponíveis em `dueKind`, `dueRules` e `locationRules`.
- **`basicKey`** identifica um dos [38 básicos](conservacao.md#de-onde-vêm-os-lembretes-dos-básicos). O assistente envia a chave no `POST` do produto de raiz com o perfil correspondente. O `PUT` conserva a chave. O detalhe e a sincronização devolvem-na mesmo quando o perfil mudou.
- **`minStock` e `keepInStock`:** `minStock` só existe em `quantity`, e `keepInStock` só em `presence` (`400 invalid_min_stock` e `400 invalid_keep_in_stock`).
- **Arquivar:** esconde o produto da lista e da pesquisa, sem perder o histórico. Arquivar duas vezes mantém a data da primeira.
- **Apagar** só funciona num produto sem lotes, receitas nem refeições (`409 product_in_use`). Se estiver em uso, pode arquivar-se. Os códigos, as conversões, as regras e os itens de listas do produto são apagados com ele. As variedades passam a produtos simples e guardam a categoria e as conversões que herdavam. Só as variedades sem perfil próprio recebem também o perfil, as regras e o tipo de validade que herdavam do pai.

## Variedades

O que são, e o que muda no stock, nas receitas e na lista, está no [modelo de dados](modelo-de-dados.md#variedades). Aqui ficam as regras do serviço.

- **Escolher o pai:** com `parentId`, o produto passa a variedade. O pai tem de ser um produto sem pai e com a mesma `dimension` e o mesmo `stockMode`, e o produto não pode ter variedades suas (`400 invalid_parent`). A base garante o mesmo pela FK.
- **Passar um produto que já existe para dentro de um pai** (já havia "Arroz agulha" e só depois se criou "Arroz"): os lotes, os códigos e as conversões ficam com ele. Como deixa de ter categoria, a app envia `categoryId` a NULL.
- **Sair do pai, ou mudar de pai:** `parentId` a NULL (a app propõe a categoria do pai), ou outro pai. Se uma unidade em uso só convertia pela conversão do pai antigo, é recusado (`409 unit_in_use`): junta-se primeiro a conversão à variedade.
- **Arquivar um pai** não arquiva as variedades.
- **No JSON:** o produto traz `parentId`. O pai não diz quais são as variedades; os clientes veem-nas pelos produtos que lhe apontam.

## Conservação

O [perfil de conservação](conservacao.md) sugere o tipo de armazenamento à entrada e depois de abrir, e indica se vale a pena pedir a data do rótulo. Os perfis estão no módulo `shared`. A API recusa uma chave desconhecida com `400 invalid_profile`.

| Onde se grava `profileKey` | Quando se aplica |
|---|---|
| Categoria | Ao criar um produto sem pai nem perfil explícito, o servidor copia a sugestão da categoria mais próxima, subindo até à raiz. Mudar a categoria ou a sugestão depois disso mantém o perfil do produto. |
| Produto ou variedade | O perfil do próprio produto prevalece. Uma variedade com `null` segue o pai. |
| Código de barras | Um perfil explícito substitui o do produto e dispensa todos os seus lembretes e preferências de localização. Com `null`, o código segue o produto. |

`"manual"` significa «Definir no lote» e interrompe a procura, mesmo numa categoria. Um produto sem perfil, nem no pai, continua a usar as regras anteriores. A migração mantém estes produtos e os dados dos lotes. As alterações à conservação no catálogo aplicam-se às próximas entradas.

No `PUT` de uma categoria, de um produto ou de um código, **`updatePreservation: true`** permite limpar `profileKey` e, no código, `afterOpenHours`, `afterThawHours` e `openingQty`. Com essa opção, os campos deste conjunto ausentes ou a `null` ficam vazios. Sem ela, só se atualizam os que tiverem valor, para que um cliente antigo possa editar o nome sem perder as instruções.

## Valores herdados

Os lembretes da casa e as localizações preferidas resolvem-se por evento. Vale a primeira regra encontrada no produto, no pai e nas categorias, da mais próxima até à raiz. A procura inclui as regras próprias do primeiro produto com perfil e termina aí. Uma sugestão de perfil na categoria não interrompe a procura das regras antigas. O [modelo de dados](modelo-de-dados.md#valores-herdados) descreve a cadeia.

Nos básicos com o perfil original, cada regra própria tem prioridade sobre o valor de origem do mesmo evento. Por exemplo, a maçã sem regra própria sugere 30 dias no frigorífico. Enviar `{"event":"fridge","days":12}` em `dueRules` personaliza o aviso. Enviar `days: null` desliga-o. Para repor os 30 dias, omitir essa regra no `PUT` e manter as restantes. No café, repor retira o aviso opcional. O cliente calcula estas sugestões a partir da chave, sem criar regras na base para os valores de origem.

Exemplo de campos do `PUT` completo de um produto ou categoria

```json
"dueKind": null,
"dueRules": [{"event": "fridge", "days": 0}, {"event": "open", "days": null}],
"locationRules": [{"event": "open", "locationId": "…"}]
```

- **Lembretes** em dias para `ambient`, `fridge`, `freezer` e `open`. Zero indica o próprio dia. `"days": null` desliga o lembrete herdado. A data impressa e o tipo de data pertencem ao lote. O campo antigo `dueKind` não identifica o que está no rótulo.
- **Localizações** preferidas para `purchase` e `open`. `"locationId": null` dispensa a preferência herdada. Se o perfil ou a embalagem pedir frio, a app continua a procurar uma localização compatível.
- **Substituição** das listas completas em cada `PUT`. Um evento omitido perde a regra própria e pode voltar a herdar.
- **Validar:** um evento repetido ou desconhecido, ou dias negativos, dão `400 invalid_rule`. Uma localização que não existe dá `400 invalid_reference`.
- **No pull,** as regras vêm à parte (`dueRules`, `locationRules`), com `id`, `productId` ou `categoryId`, e versão, como as conversões. Os clientes calculam com elas o valor efetivo e a origem, com o código do `shared`.

## Códigos de barras

- **Formato:** de 1 a 64 caracteres, sem espaços; os espaços à volta são retirados (`400 invalid_barcode`).
- **Únicos:** cada código pertence a um só produto da casa. O erro `409 barcode_taken` diz a que produto pertence.
- **Editar** substitui o código, a marca, a descrição, `packQty` e `storage`. Para os campos novos aplica-se [`updatePreservation`](#conservação).
- **`storage`** indica como se arruma esta embalagem na compra (`ambient`, `fridge` ou `freezer`). Se tiver valor, prevalece sobre o tipo de armazenamento do perfil. Quando todo o comportamento muda, como no saco de cebola picada congelada, escolhe-se `"profileKey": "frozen"`. Os clientes já não o mostram nem o mudam: escolher um perfil para o código manda `storage` a NULL.
- **`afterOpenHours` e `afterThawHours`** guardam as instruções do rótulo após abrir e após descongelar por completo, em horas inteiras positivas (`400 invalid_rule`). Ficam a `null` se a embalagem não indicar um prazo.
- **`packQty`** é o conteúdo comprado e **`openingQty`** o de cada unidade que se abre separadamente. Num conjunto de quatro pacotes de 1 L, enviam-se `"packQty": "4000"` e `"openingQty": "1000"`. A quantidade de abertura é opcional, só se indica em g ou ml e tem de dividir o conteúdo total sem resto (`400 invalid_quantity`). Sem ela abre-se a embalagem toda. Num produto contado à unidade abre-se sempre uma unidade.
- **Mudar de produto:** um código não muda de produto; apaga-se e cria-se no outro.
- **Num pai:** também pode ter códigos, para as embalagens que não dizem a variedade ("Batata 3 kg").
- **`GET /barcodes/{code}`:** é o que a app usa quando está online. Sem rede, procura o código nos dados guardados no telemóvel. Para um código desconhecido, há a sugestão do [Open Food Facts](open-food-facts.md).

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
  - as unidades dos ingredientes, dos itens de listas e das entradas do plano;
  - num pai, as mesmas unidades nas variedades que usam a conversão dele.
- **Variedades:** usam as conversões do pai para as unidades que não têm. Uma conversão da variedade para a mesma unidade ganha à do pai.

## Unidades da casa

- **Unidades do sistema:** as da migração V2 não se alteram nem se apagam (`403 system_unit`).
- **Dimensão e fator:** uma unidade da casa tem as duas coisas ou nenhuma (`400 invalid_value`). Sem nenhuma, é uma embalagem. O fator tem até 6 casas decimais.
- **O que se pode mudar:**
  - o nome, o plural, a abreviatura e o fator mudam sempre, porque as quantidades estão guardadas na unidade base;
  - a dimensão só muda se a unidade não estiver em uso (`409 unit_in_use`);
  - uma unidade em uso não se apaga (`409 in_use`).
- **Nomes únicos:** entre todas as unidades, incluindo as do sistema, sem distinguir maiúsculas.

## Categorias

- **Campos:**
  - o nome (até 100 caracteres, único sem distinguir maiúsculas na casa toda) e `sortOrder`, que ordena os irmãos;
  - `parentId`, NULL numa raiz;
  - os [valores herdados](#valores-herdados): `dueKind`, `dueRules` e `locationRules`;
  - as sugestões opcionais de `dimension`, `displayUnitId`, `stockMode` e [`profileKey`](#conservação) para um produto novo.
- **Ciclos:** o pai de uma categoria não pode ser ela própria nem uma subcategoria dela (`400 category_cycle`).
- **Sugestões:** `displayUnitId` precisa de `dimension` e tem de ser uma unidade dessa dimensão (`400 invalid_value`).
- **Apagar:** as subcategorias e os produtos passam para a categoria de cima, ou ficam sem categoria se ela for uma raiz. As regras dela são apagadas com ela.
- **No JSON:** `GET /categories` traz todas, numa lista plana com `parentId`, as regras e as sugestões. A árvore monta-se no cliente.

## Localizações e lojas

- **Campos:** o nome (até 100 caracteres, único sem distinguir maiúsculas) e `sortOrder`; a localização tem também `storage` (`ambient`, por omissão, `fridge` ou `freezer`), o [tipo de armazenamento](modelo-de-dados.md#armazenamento).
- **Mudar o tipo de uma localização ou apagá-la** põe os lotes que lá estão em «Verificar», mantendo os avisos que já existiam. A alteração da ficha do sítio deixa intactas as datas de congelação e descongelação dos lotes.
- **Apagar** deixa NULL onde a localização ou a loja era usada (lotes, listas). As [regras de localização](#valores-herdados) que usavam a localização são apagadas, e esses produtos podem voltar a herdar.

## Erros

São os mesmos do resto da API (`{code, message}`, ver [autenticação](autenticacao.md#erros)).

Os códigos específicos do catálogo estão nas secções acima: `invalid_parent`, `invalid_category`, `invalid_rule` e `category_cycle` são os da hierarquia. Se o serviço não validar algo antes e for a base de dados a recusar, a resposta é um destes erros genéricos:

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

- **Pesquisa e paginação no servidor:** não há, porque os produtos de uma casa são poucos e os clientes filtram do seu lado.
