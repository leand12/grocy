# Conservação dos alimentos

Ao arrumar as compras, confirma a data do rótulo, se existir: o sítio (Despensa, Frigorífico ou Congelador) vem do perfil. Ao abrir uma embalagem, indica só o que abriste. Se o rótulo disser «consumir em 24 horas», podes guardar essa instrução apenas no lote ou no código de barras para as compras seguintes.

Por exemplo, num conjunto de quatro latas de 120 g, regista 480 g como conteúdo comprado e 120 g como unidade de abertura. Ao gastar 40 g ficam 80 g abertos no frigorífico e 360 g fechados na despensa. Só os 80 g recebem o prazo após abertura. Desfazer repõe o lote original.

## Perfis

Abre **Conservação** na ficha do produto para comparar os perfis. O painel mostra-os todos, agrupados pelo estado em que o produto fica ao comprar: Ambiente, Refrigerado e Congelado, cada um com o ícone do seu tipo. «Definir no lote» fica no fim, porque não tem um tipo. Depois de escolheres, o perfil continua visível no formulário, com a etiqueta de onde vem ("de Laticínios", "exceção") e o que faz.

Se tens dúvidas entre dois perfis, vê o que muda ao abrir. O leite UHT fica na despensa até abrires o pacote. Para o leite fresco, escolhe «Embalado refrigerado» porque já vem do frio. Na compra, segue as indicações da embalagem.

O perfil sugere um percurso. A categoria sugere um perfil quando se cria um produto. Uma variedade pode seguir o pai. Um código que escolhe outro perfil substitui todo o conjunto de sugestões, incluindo os lembretes do alimento. Ver [catálogo](catalogo.md#conservação).

| Perfil | Exemplos dos básicos | Comportamento |
|---|---|---|
| Embalado ambiente | Arroz, feijão seco, pão, azeite, água, café | Ambiente, com opção de indicar o rótulo |
| Ambiente, sem data | Sal, açúcar | Dispensa a pergunta sobre a data |
| Fresco inteiro | Cebola, batata, alho, tomate, banana | Ambiente, e refrigerado para a parte cortada a granel. Abrir a rede não conta como cortar cada peça |
| Fresco refrigerado | Limão, laranja, maçã, cogumelos, cenoura, alface, ervas | Refrigerado, com lembrete de frescura quando definido |
| Embalado refrigerado | Ovos, iogurte, manteiga, fiambre embalado | Refrigerado e rótulo. Num conjunto contado à unidade abre-se uma unidade |
| Refrigerado depois de abrir | Leite e natas UHT | Ambiente até à abertura, refrigerado depois. Também serve para conservas com essa indicação |
| Fresco de balcão | Carne picada do talho | Refrigerado e indicação do vendedor. Rever o lote antes de voltar a contar com ele se passar o dia do lembrete |
| Comprado congelado | Uma embalagem de bacalhau ultracongelado | Congelado e instruções de origem |
| Preparado em casa | Sobras registadas como produto próprio | Refrigerado. Sem duração genérica: o lembrete vem dos dias de Frigorífico do produto ("Sopa", 4 dias) |
| Definir no lote | Bacalhau sem apresentação especificada | Escolha manual. Sem herdar uma duração da peixaria |

## Personalizar os lembretes

Em **Catálogo → Editar → Conservação**, procura **Lembretes da casa**. Cada lembrete tem um interruptor na linha do nome e, ligado, os dias por baixo, com "Repor" ao lado quando os mudaste. Dos 38 básicos, 25 já têm lembretes ligados, cinco têm sugestões opcionais e oito ficam sem estimativa. As alterações só afetam as próximas entradas, mesmo quando ainda tens embalagens fechadas em casa.

- Para rever as maçãs aos 12 dias, troca 30 por 12 e guarda. **Repor** recupera os 30 dias. Desligar o interruptor deixa as próximas compras sem esse lembrete.
- Para o café moído, liga o interruptor. Ficam os 21 dias sugeridos, ou escreve outro número. **Repor** volta aos 21, e desligar o interruptor volta a deixá-lo sem lembrete.
- Para criar um lembrete que o produto não traz, abre **Mais opções de conservação**, liga o interruptor desse acontecimento e escreve os dias, ou 0 para o próprio dia. Numa variedade que segue o pai, um lembrete do pai aparece ligado, com "Herda 30 dias, de Maçã"; desligá-lo grava a exceção. A categoria só sugere o perfil quando se cria o produto, e não tem lembretes.

Cada lembrete é independente. Se mudares o lembrete de compra do pão, o de congelação mantém-se. O nome do produto pode mudar. Se escolheres outro perfil, as recomendações de origem ficam suspensas até voltares ao perfil original.

## O que a data significa

- **Consumir até** é uma data-limite de segurança nas condições indicadas. Vale até ao fim do dia. Se já passou, a aplicação exclui o lote das sugestões de consumo.
- **Consumir de preferência antes de** refere-se à qualidade. A aplicação conserva a precisão do mês ou do ano e usa o último dia para ordenar. Uma preferência ultrapassada pede revisão.
- **Confirmar data** identifica datas cujo tipo não se conhece. Para confirmar, abre o lote e regista o que está na embalagem. Depois dessa data, o lote fica fora da seleção automática enquanto houver dúvida.
- **Rever** é um lembrete da casa. Quando chega, o "Hoje" pergunta «Ainda está bom?», e o painel do lote tem o mesmo botão. Responder que sim dispensa-o, sem apagar o rótulo. O dia da compra é o dia zero. Sem data de compra, um acerto de inventário não inicia uma contagem.
- **Instruções depois de abrir ou descongelar** escrevem-se em horas ou em dias, como vierem no rótulo ("24 horas", "3 dias"), guardam-se em horas e contam horas completas a partir de um instante conhecido. Em dias, "1 dia" a partir das 23h ia até ao fim do dia seguinte, quase o dobro. Uma instrução de 24 horas às 18h termina 24 horas depois, mesmo numa mudança de hora. Se houver também uma data-limite aplicável, vale o primeiro limite a terminar.

A ausência de lembrete não garante segurança. O registo de um frigorífico não mede a sua temperatura. Seguir sempre as condições da embalagem. Ver [EFSA sobre as datas](https://www.efsa.europa.eu/pt/safe2eat/food-date-labelling) e [Regulamento (UE) n.º 1169/2011, artigos 24.º e 25.º e anexo X](https://eur-lex.europa.eu/eli/reg/2011/1169/oj?locale=pt).

## De onde vêm os lembretes dos básicos

Os [valores de origem](../shared/src/commonMain/kotlin/io/github/leand12/grocy/catalog/BasicFood.kt) são escolhas de planeamento. As referências orientam as estimativas. Os dias concretos incluem arredondamentos e opções conservadoras para alimentos genéricos. Não há datas-limite de segurança pré-preenchidas.

Cada coluna conta dias a partir do acontecimento indicado. Na compra, só se usa o lembrete se faltar a data do rótulo. Depois de abrir, um prazo do rótulo substitui o lembrete de abertura. A congelação doméstica conta desde a transferência confirmada. Um travessão significa que a app não sugere um número para esse caso.

| Produto | Compra | Abertura | Congelação | Critério e fontes |
|---|---|---|---|---|
| Limão e laranja | 14 no frigorífico | — | — | Frescura dos citrinos. [Kansas State][ks] |
| Maçã | 30 no frigorífico | — | — | Revisão ao fim de cerca de um mês. [Kansas State][ks] |
| Banana e tomate | 2 à temperatura ambiente | — | — | Verificar a maturação, que depende do estado à compra. [Kansas State][ks] |
| Batata e cebola | 14 à temperatura ambiente | — | — | Rever as condições de armazenamento e a qualidade. [Clemson][pantry] e [Nebraska][unl] |
| Alho | 30 à temperatura ambiente | — | — | Cabeça inteira, em lugar seco e ventilado. [UC Davis](https://postharvest.ucdavis.edu/produce-facts-sheets/garlic) |
| Cenoura | 14 no frigorífico | — | — | Frescura. [Kansas State][ks] |
| Alface | 7 no frigorífico | — | — | Inteira. [Kansas State][ks] |
| Salsa e coentros | 7 no frigorífico | — | — | Ervas frescas. [Universidade da Florida](https://ask.ifas.ufl.edu/publication/fs225) |
| Cogumelos | 1 no frigorífico | — | — | Rever cedo, dada a variação da frescura inicial. [Kansas State][ks] |
| Pão | 3 à temperatura ambiente | — | 90 | Pão simples. [Clemson][pantry] e [FSA][fsa] |
| Pão de forma | Rótulo | — | 90 | Embalado. [FSA][fsa] |
| Carne picada | 0 no frigorífico | — | 60 | Rever no dia da compra. A indicação de um dia pressupõe no máximo 2 °C e a de congelação, no máximo −18 °C. [ASAE](https://www.asae.gov.pt/ficheiros-externos-avaliacao-riscos/folhetos-consumidor-20032017-carne-picada-pdf.aspx#page=2) |
| Bacalhau | Manual | — | — | A apresentação pode ser salgada seca, demolhada ou congelada. Seguir as indicações do produto. |
| Fiambre | Rótulo | 3 no frigorífico | — | Fiambre embalado. Revisão no início do intervalo de referência. [FoodSafety.gov](https://www.foodsafety.gov/food-safety-charts/cold-food-storage-charts) |
| Ovos | Rótulo | — | — | Os 28 dias de referência contam da postura. [Regulamento Delegado (UE) 2022/2258](https://eur-lex.europa.eu/legal-content/PT/ALL/?uri=CELEX%3A32022R2258) |
| Iogurte | Rótulo | Rótulo | — | Varia com o produto e a embalagem. [EFSA][efsa] |
| Manteiga | 30 no frigorífico | — | 180 | Qualidade. [Nebraska][unl] |
| Leite e natas UHT | Rótulo | Rótulo | — | Frigorífico após abrir. [EFSA][efsa] |
| Arroz e farinha | 90 à temperatura ambiente | — | — | A escolha inclui versões integrais. [Iowa State](https://spendsmart.extension.iastate.edu/pantry-picks/brown-rice/) e [Nebraska][unl] |
| Massa, grão-de-bico e feijão | 365 à temperatura ambiente | — | — | Produtos secos. [Clemson][pantry] |
| Azeite e óleo | 180 à temperatura ambiente | 90 | — | Qualidade e oxidação. [Nebraska][unl] |
| Vinagre | Rótulo | 365 opcionais | — | Revisão de qualidade. [Clemson](https://hgic.clemson.edu/factsheet/food-selection-storage/) |
| Sal e açúcar | — | — | — | Sem lembrete automático. [Regulamento (UE) 1169/2011, anexo X](https://eur-lex.europa.eu/eli/reg/2011/1169/oj?locale=pt) |
| Pimenta, louro e colorau | Rótulo | 365 opcionais | — | Aroma das ervas e especiarias secas. [Universidade da Florida](https://gardeningsolutions.ifas.ufl.edu/plants/edibles/vegetables/preserving-herbs-and-spices/) |
| Água | Rótulo | Rótulo | — | Seguir as condições da embalagem. [EFSA][efsa] |
| Café | Rótulo | 21 opcionais | — | Aroma do café moído. [Tufts](https://www.nutritionletter.tufts.edu/general-nutrition/think-before-you-throw-out-healthy-food/) |

[ks]: https://bookstore.ksre.k-state.edu/download/at-home-safe-food-handling-its-in-your-hands_MF2465#page=7
[pantry]: https://hgic.clemson.edu/factsheet/food-storage-pantry/
[unl]: https://food.unl.edu/free-resource/food-storage/
[fsa]: https://www.gov.uk/government/publications/how-to-chill-freeze-and-defrost-food-safely/how-to-chill-freeze-and-defrost-food-safely
[efsa]: https://www.efsa.europa.eu/en/news/efsa-advises-food-suppliers-information-consumers

Passado o dia de revisão de um fresco de balcão ou da abertura do fiambre, a aplicação deixa de selecionar esse lote automaticamente até ser revisto. Continua no inventário, e gastá-lo à mão, a partir do painel dele, continua possível. Revê-se com «Ainda está bom», no "Hoje" ou no painel do lote. Um lembrete de aroma do café não impede a seleção.

## Operações e seleção automática

1. A compra e a arrumação da lista guardam as condições aplicadas. Um lote num sítio mais quente do que o perfil pede (um refrigerado na Despensa) fica por verificar, e continua por verificar depois de ir para o sítio certo, porque esteve fora do frio. Mais frio não conta: o leite UHT fechado no Frigorífico não pede a Despensa, e antes, ao voltar para ela, ainda ficava por verificar. O Congelador é à parte, porque congelar muda o alimento e tem a confirmação própria. As sobras sem data também não ficam por verificar à entrada: acabaram de ser feitas.
2. O painel **Abrir** mostra para onde vai a parte aberta. Mostra o prazo em horas se já estiver registado. Se faltar, podes indicá-lo ao abrir uma embalagem. O prazo só se aplica à parte aberta. Para corrigir uma instrução anterior, edita o lote. Abrir e mudar de sítio separam apenas a quantidade afetada. Uma abertura desconhecida num acerto completa-se na edição do lote, e só se pede o que é preciso para contar: a hora, se houver um prazo em horas; só o dia, se houver um lembrete em dias depois de aberto (o fiambre); nada, se a parte aberta só vai para o frio (o leite UHT).
3. Na congelação em casa, a app pede para confirmar a aptidão, as condições e o cumprimento dos prazos ("Confirmar e congelar" ou "Cancelar"). Uma congelação confirmada a tempo conserva o rótulo original como histórico e inicia o eventual lembrete de qualidade. Depois do limite, não há prolongamento. Sem confirmar, o lote não muda: havia "Mover sem confirmar", mas o lote ficava por verificar no congelador, a pedir frio, e não havia como confirmar a congelação ali. O servidor também recusa levar um lote para o congelador sem a confirmação.
4. Ao retirar uma porção do Congelador, deixa de se aplicar o lembrete do Congelador. No Frigorífico, a instrução após descongelação conta logo a partir da saída, sem se confirmar o fim: fica mais cedo do que o rótulo pede, nunca mais tarde. Uma peça grande, que demore mais de um dia, corrige o prazo desse lote em **Editar**. Sem instrução na embalagem, vale o lembrete da casa do Frigorífico desse produto, a contar da saída do Congelador: um frango congelado em casa, com 2 dias no Frigorífico, lembra 2 dias depois de sair. Sem ele, um lote descongelado ficava sem lembrete nenhum. Antes pedia-se para confirmar o fim em **Editar**, e até lá o lote contava como condição pendente: ficava fora da escolha automática, das receitas e do que falta, e quem se esquecia via a pescada do jantar em falta. Descongelar fora do frio fica por verificar. Se for para cozinhar diretamente conforme a embalagem, descontar a porção do congelador. Uma possível recongelação exige revisão. Ver [EFSA sobre abertura e descongelação](https://www.efsa.europa.eu/en/news/efsa-advises-food-suppliers-information-consumers).
5. O inventário inclui tudo o que existe. O cálculo da lista, a disponibilidade e o desconto das receitas usam [a mesma verificação](../shared/src/commonMain/kotlin/io/github/leand12/grocy/stock/Preservation.kt). Um limite ultrapassado ou uma condição pendente excluem o lote. Uma preferência ou um simples lembrete de frescura ultrapassado permitem continuar a contá-lo. Para refeições futuras sem hora, exige-se cobertura até ao fim do dia.

Ver também [modelo de dados](modelo-de-dados.md#armazenamento) e [pedidos da API de stock](stock.md#comprar).
