# Plano de refeições

A API do plano cobre as refeições do dia, as rotações de N semanas, as alterações pontuais e o plano resolvido de cada data.
As tabelas e a regra do plano de uma data estão no [modelo de dados](modelo-de-dados.md#plano-de-refeições). Este documento descreve as rotas e as regras que o serviço aplica.

O plano é só online: o telemóvel não o guarda (ver [Sincronização](modelo-de-dados.md#que-tabelas-o-telemóvel-guarda)).
O código está em `server/src/main/kotlin/…/plan/`.

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET/POST /meal-slots`, `PUT/DELETE /meal-slots/{id}` | As refeições do dia (pequeno-almoço, almoço…): nome e ordem |
| `GET /meal-rotations`, `POST`, `GET/PUT/DELETE /meal-rotations/{id}` | Rotações; o `GET` de uma traz as entradas, por célula |
| `PUT /meal-rotations/{id}/cells/{week}/{weekday}/{slotId}` | Substitui as entradas de uma célula da rotação |
| `GET /meal-plan?from=…&to=…` | O plano resolvido de cada data e refeição, de `from` a `to` (inclusive) |
| `PUT /meal-plan/{date}/{slotId}`, `DELETE` | Alteração pontual de uma refeição numa data; o `DELETE` volta à rotação |

**Respostas:** criar responde `201`, editar `200` e apagar `204`. Substituir uma célula ou uma alteração pontual responde `200` com as entradas gravadas.

## Refeições do dia

- **Campos:** só nome (até 100 caracteres, único sem distinguir maiúsculas) e `sortOrder`. Usam o mesmo serviço das categorias, localizações e lojas.
- **Sem valores iniciais:** a migração não cria refeições. A app cria-as na primeira utilização, para os nomes ficarem na língua de quem as escreve.
- **Apagar:** uma refeição usada numa rotação ou numa alteração pontual não se apaga (`409 in_use`).

## Rotações

- **Campos:**
  - o nome tem até 100 caracteres;
  - `weekCount` vai de 1 a 8 semanas;
  - `startsOn` tem de ser uma segunda-feira, porque é o início da semana A (`400 invalid_starts_on`);
  - `endsOn` é exclusivo e opcional (sem ele, a rotação não tem fim).
- **Sem sobreposições:** só há uma rotação ativa em cada data (`409 rotation_overlap`).
- **Começar uma rotação nova:** ao criar, se a rotação ativa no início da nova não tem fim e começou antes, passa a terminar onde a nova começa, na mesma transação. É o caso normal: "Verão a partir de 7 de junho" fecha o "Inverno". Editar uma rotação não fecha nenhuma.
- **Editar:** substitui os quatro campos. Encolher o ciclo com entradas nas semanas que desaparecem dá `409 rotation_weeks_in_use`; esvaziam-se primeiro essas células.
- **Apagar:** as entradas vão com a rotação; as alterações pontuais ficam.

### Células

Uma célula é uma refeição num dia de uma semana do ciclo: `week` (0 = A, até `weekCount − 1`), `weekday` (1 = segunda, 7 = domingo) e a refeição do dia.
- **Substituir:** `PUT …/cells/{week}/{weekday}/{slotId}` com `{"entries": [...]}` substitui as entradas da célula, pela ordem dada. Com `[]`, a célula fica vazia.
- **Porquê por célula:** uma rotação de 8 semanas pode ter mais de cem entradas, e mudar o jantar de terça da semana B não deve obrigar a enviar tudo.

## Entradas

As células e as alterações pontuais têm as mesmas entradas:

| `kind` | Campos | Notas |
|---|---|---|
| `recipe` | `recipeId`, `servings` | Porções positivas, com até 2 casas decimais |
| `product` | `productId`, `qty`, `unitId` | `qty` na unidade `unitId` (ou na base), guardada na base; a unidade tem de converter |
| `note` | `note` | Texto livre ("jantar em casa da avó") |

- **Campos de cada tipo:** cada tipo só aceita os seus campos (`400 invalid_entry`). A receita e o produto também podem ter uma `note`.
- **Referências:** uma receita ou um produto que não existe dá `400 invalid_reference`.
- **Variedades:** um produto pai ("Iogurte") aceita qualquer produto da família no [o que falta](lista-de-compras.md#o-que-falta); uma variedade, só essa. A entrada não muda quando chega o dia.
- **Arquivados:** uma receita ou um produto arquivado continua no plano. Uma receita no plano não se apaga (ver [receitas](receitas.md#receitas-e-ingredientes)), e um produto também não.

## O plano de uma data

`GET /meal-plan?from=…&to=…` (de 1 a 62 dias, `400 invalid_range`) devolve, por data e pela ordem das refeições do dia, as células com entradas:
- **Alteração pontual:** se há uma para essa data e refeição, `source` é `override` e vêm as entradas dela. Sem entradas, a refeição foi saltada (jantar fora), e a célula vem na mesma, vazia.
- **Rotação:** senão, se há uma rotação ativa nessa data (`startsOn ≤ D < endsOn`), vem a célula da semana `((D − startsOn) / 7) mod weekCount` e do dia `isodow(D)`, com `source` = `rotation`, `rotationId` e `week`.
- **Células vazias:** não vêm.
- **Feita:** cada célula diz se a refeição já foi feita, em `done` (ver [Refeições feitas](#refeições-feitas)).

### Alterações pontuais

- **Substituir:** `PUT /meal-plan/{date}/{slotId}` com `{"entries": [...]}` cria a alteração, se ainda não existir, e substitui as entradas. Com `[]`, a refeição fica saltada.
- **Apagar:** `DELETE` apaga a alteração e volta à rotação (`404 override_not_found` se não havia).

## Refeições feitas

Uma refeição está **feita** quando alguém cozinhou para ela: o "Cozinhei" fica ligado à refeição, e não há outro botão nem outra tabela.
- **Ligar:** `POST /recipes/{id}/cook` aceita `mealDate` e `slotId`, os dois ou nenhum (`400 invalid_meal`). A receita tem de estar no plano resolvido dessa data e dessa refeição (`400 recipe_not_planned`). O batch guarda-os em `stock_batch.meal_date` e `meal_slot_id` (ver [Cozinhar](receitas.md#cozinhar)).
- **Uma vez por refeição:** só pode haver um batch por desfazer ligado a cada refeição (`409 meal_already_done`, com quem e quando). Quem quiser cozinhar outra vez cozinha sem a refeição, e esse não marca nada. Um índice único garante-o, mesmo com duas pessoas ao mesmo tempo.
- **Desfazer** o "Cozinhei" no histórico desmarca a refeição, porque só contam os batches por desfazer.
- **Qualquer data:** cozinhar hoje o jantar de amanhã, aberto no plano de amanhã, marca o jantar de amanhã.
- **No plano resolvido:** cada célula traz `done`, com `{batchId, userId, cookedAt}`, ou NULL. A refeição feita fica feita mesmo que o plano mude depois.
- **O que falta** não conta as refeições feitas, com todas as entradas: a receita e o resto que vinha com ela (ver [O que falta](lista-de-compras.md#o-que-falta)).
- **Uma refeição do dia apagada:** o batch fica, com `meal_slot_id` a NULL, e deixa de marcar o que quer que seja.
- **Porquê no batch:** o "feito" é o "Cozinhei" que o desconta, por isso não pode ficar diferente do stock. Uma refeição sem receita (uma nota, ou só produtos) não se marca como feita.

## Erros

| Código | Estado | Quando |
|---|---|---|
| `invalid_starts_on` | 400 | uma rotação que não começa numa segunda-feira |
| `invalid_entry` | 400 | uma entrada com campos de outro tipo, ou sem os seus |
| `invalid_range` | 400 | um intervalo de datas ao contrário ou com mais de 62 dias |
| `rotation_overlap` | 409 | uma rotação sobreposta a outra |
| `rotation_weeks_in_use` | 409 | encolher o ciclo com entradas nas semanas que desaparecem |
| `rotation_not_found`, `meal_slot_not_found`, `override_not_found` | 404 | a rotação, a refeição ou a alteração pontual não existe |

Os erros genéricos (`invalid_reference`, `invalid_servings`, `invalid_quantity`, `unit_not_convertible`, `invalid_date`, `invalid_value`, `in_use`…) são os do [catálogo](catalogo.md#erros) e das [receitas](receitas.md#erros).

## Fica para depois

- **Rotações em paralelo** ficam fora da v1 (ver [Fora da v1](modelo-de-dados.md#fora-da-v1)).
