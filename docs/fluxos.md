# Fluxos dos clientes

Os percursos que decidem a app, no Android e na web, com as decisões e o porquê de cada uma. Os ecrãs vêm depois, a partir dos protótipos. Aqui fica o que acontece em cada passo e as regras que os clientes seguem.
As regras do servidor estão nos outros docs, e este só as refere.

## Percursos

| # | Percurso | Onde | Porque decide |
|---|---|---|---|
| 1 | [Na loja, sem rede](#1-na-loja-sem-rede) | Android | É a única parte offline, e usa-se com pressa e numa só mão |
| 2 | [Chegar a casa e arrumar](#2-chegar-a-casa-e-arrumar) | Android | É o que mantém o stock certo. Se for chato, ninguém o faz, e o resto da app deixa de servir |
| 3 | [Ler um código](#3-ler-um-código) | Android | É por aqui que entram os produtos. Decide se o catálogo cresce depressa |
| 4 | [Gastar no dia a dia](#4-gastar-no-dia-a-dia) | os dois | Decide o ecrã inicial |
| 5 | [Cozinhar uma receita](#5-cozinhar-uma-receita) | os dois | Junta as receitas, o stock e o desfazer |
| 6 | [Planear a semana e encher a lista](#6-planear-a-semana-e-encher-a-lista) | sobretudo web | Liga o plano ao "o que falta" |
| 7 | [Primeira utilização](#7-primeira-utilização) | os dois | Decide como a app se liga a uma casa |

## Navegação

- **Ecrã estreito** (o telemóvel, ou a web num telemóvel): uma barra em baixo com Hoje, Despensa, Lista, Plano e Receitas, e o botão para ler códigos sempre à vista. Na web, que não tem câmara, o botão abre só o campo onde se escreve o código.
- **Ecrã largo** (a web num computador, ou um tablet): os mesmos cinco destinos numa barra lateral, mais Catálogo (produtos, unidades, categorias, localizações, lojas e refeições do dia) e Definições. No topo da barra fica o campo onde se escreve o código. Serve também para um leitor USB, que escreve como um teclado e acaba com Enter.
- **Largura de leitura:** num ecrã largo, as listas e os formulários ficam ao centro, com 720 dp no máximo, porque linhas mais compridas leem-se mal. Com espaço para duas colunas, a Despensa abre a ficha do produto ao lado da lista, que fica onde estava.
- **O botão de ler não tapa nada:** as listas com ele deixam espaço livre no fim, para o último item subir acima do botão.
- **Em qualquer ecrã,** o catálogo, o histórico e as definições também ficam no menu do topo.
- **Pela largura, e não pela plataforma:** um tablet Android tem a barra lateral, e a web num telemóvel tem a barra em baixo. O catálogo é o mesmo nos dois.
- **Os separadores guardam onde se estava:** voltar a um separador repõe o ecrã em que se estava nele. Tocar no separador onde já se está volta ao início dele (de uma receita aberta, à lista das receitas). Um ecrã interior (uma receita, a rotação) deixa marcado o separador a que pertence.

## Regras comuns

- **Desfazer:** a resposta de cada operação de stock traz o batch, por isso a app mostra sempre "Desfazer" logo a seguir. Para mais tarde, há o histórico (ver [Desfazer](stock.md#desfazer)).
- **Sem confirmações:** arrumar, gastar e cozinhar fazem-se com um toque. O ecrã já mostra o que vai acontecer, e o desfazer faz as vezes da confirmação.
- **O que não se desfaz pergunta antes:** apagar uma receita perde as instruções e os ingredientes, por isso pede confirmação e lembra que arquivar a esconde sem perder nada.
- **Sair com alterações por guardar** pergunta "Descartar alterações?", pela mesma razão: o que se escreveu e não se guardou não se recupera.
- **Guardar um formulário** (um produto, uma receita, uma rotação, uma categoria):
  - "Guardar" só fica ativo quando há alterações, e enquanto o pedido corre mostra que está a guardar. Depois de guardar, desliga-se outra vez, e é isso que confirma que não ficou nada por guardar;
  - guardar uma edição volta ao ecrã de onde se veio, com "«Arroz» guardado" num aviso em baixo. Um aviso no próprio formulário passava despercebido, sobretudo num formulário comprido;
  - criar um produto é a exceção: fica no formulário, porque o passo seguinte é juntar os códigos e as conversões. O aviso diz "«Arroz» criado. Junta agora os códigos e as conversões.", e o ecrã desce até eles. Uma receita nova abre-se no lugar do formulário;
  - o que se grava à parte do "Guardar" (um código, uma conversão, uma imagem) fecha o painel e mostra o mesmo aviso.
- **Criar onde se escolhe:** onde se escolhe um produto ou uma categoria, e o que se procura não existe, cria-se ali, já com o texto escrito, sem sair do que se estava a fazer. O que se criou fica escolhido. Precisa de rede, como tudo o que muda o catálogo.
- **O telemóvel sem rede:**
  - a lista de compras funciona toda (ver [Offline](arquitetura.md#offline));
  - o stock vê-se, porque os lotes estão guardados no telemóvel, mas as ações ficam desligadas;
  - as receitas e o plano dizem "Precisa de rede" e não ficam em cache.
- **Quantidades:** aparecem na unidade de visualização do produto. Quando ela é a base da massa ou do volume, é automática: g ou ml até 1000, e kg ou L daí para cima, com duas casas decimais (uma a partir de 10), por isso 10 801 g lê-se "10,8 kg". Na Despensa e na ficha, o stock conta-se também em embalagens inteiras, a do código de cada lote ou, sem código, a do preferido: "8 × 330 ml + 6 × 200 ml", ou "2 × 1 kg + 500 g" com o aberto no resto, e o total ao lado. Nas contagens à unidade não, porque "8 un" lê-se melhor do que "2 × 4 un". Os lotes num congelador mostram-se na unidade base (g ou kg, ml ou L), porque o que se congela vai quase sempre ao peso, e o total diz à parte quanto está congelado: "4 un · 400 g congelado". Fora do congelador, voltam à unidade de visualização. As ações rápidas contam unidades ou embalagens (ver [Gastar no dia a dia](#4-gastar-no-dia-a-dia)). Para uma quantidade exata, escreve-se o número e escolhe-se a unidade. Só aparecem as unidades que convertem para o produto.

## 1. Na loja, sem rede

1. Abre-se a lista da loja onde se está. Os itens aparecem agrupados pela categoria raiz (Legumes e vegetais, e não Tubérculos), pela ordem das categorias.
2. Um toque risca o item, e ele desce para "No carrinho".
3. Também se pode ler o código da embalagem. A app procura-o no telemóvel e risca o item desse produto, guardando a marca lida:
   - se o item estiver noutra lista, passa para esta, porque o lote fica com a loja da lista;
   - se o código for de uma variedade e a lista tiver o pai ("Batata"), risca esse item e passa-o para a variedade;
   - se o produto não estiver em lista nenhuma, é acrescentado já riscado.
4. Para acrescentar um item, escreve-se o nome. A app sugere produtos e, no fim, "Acrescentar «…» como texto". Sem quantidade, o item conta como uma embalagem, e a lista diz qual: a marca e o conteúdo do código lido ou do preferido ("1 embalagem · Mimosa 1 L"). Um item em texto livre tem um ícone de nota e o atalho "Associar a um produto", que procura pelas palavras do texto e funciona sem rede; também se associa ao arrumar (percurso 2).
5. "Não há aqui" passa o item para outra lista.
6. Em baixo aparece o estado da sincronização: "3 alterações por enviar" ou "Sincronizado às 18:42". Com rede, vê-se também o que outra pessoa riscou, e quem foi.

**Decisões:**
- **O preço só se pede ao ler o código:** riscar lendo o código abre um painel com a marca, o último preço nessa loja (já preenchido) e o botão "Riscar". Com um toque simples, risca sem perguntar nada. Pedir sempre o preço atrasava quem está com pressa; nunca o pedir deixava o histórico de preços vazio.
- **Código desconhecido sem rede:** sem rede não se criam produtos. O item entra como texto livre, já riscado, e o código não fica guardado. Em casa, quando se associar o item a um produto, lê-se outra vez a embalagem, que está ali à mão. Guardar o código na nota seria um remendo.
- **Uma lista de cada vez,** com um seletor no topo. Quem está numa loja só precisa da lista dela, e uma vista com todas só faz ruído.
- **Os riscados descem:** vão para a secção "No carrinho", que se pode fechar, para a lista do que falta ir encolhendo.

## 2. Chegar a casa e arrumar

1. Com rede e com itens riscados, a lista mostra o botão "Arrumar 12 itens".
2. Um toque [aplica](stock.md#aplicar-a-lista) tudo, de todas as listas, com os valores por omissão. Aparece "12 itens arrumados · Desfazer".
3. A seguir abre "O que entrou", com os lotes criados e a localização e a validade de cada um. Os que ficaram sem validade aparecem destacados, e a data corrige-se ali mesmo.
4. Os itens em texto livre ficam em "Por associar". Escolhe-se o produto, ou lê-se o código (percurso 3), e arruma-se outra vez.
5. Se a lista mudou entretanto (`409 list_changed`), a app sincroniza e tenta outra vez. Só pergunta alguma coisa se os itens riscados já não forem os mesmos.
6. Sem rede, o botão fica desligado e diz "Arrumar precisa de rede".

**Decisões:**
- **Corrigir depois, em vez de rever antes:** a app aplica logo, e as correções fazem-se em "O que entrou". Um ecrã de revisão antes seria passado à frente quase sempre. As correções a um lote não ficam no histórico (ver [Editar um lote](stock.md#editar-um-lote)).
- **A validade não é obrigatória:** o lote de um produto sem regra de validade na compra (nem herdada) fica sem data e aparece destacado. O sal não precisa de data, e exigi-la fazia de cada compra um formulário.

## 3. Ler um código

O botão para ler códigos aparece em todos os ecrãs do Android.

1. Lê-se o código. Com rede, a app pergunta ao servidor (`GET /barcodes/{code}`); sem rede, procura no telemóvel.
2. **Código conhecido:** abre a ficha rápida do produto, com quanto há, os lotes e as validades. As ações são gastar, abrir, comprar, deitar fora, mudar de sítio, congelar, descongelar, acertar e pôr na lista. Congelar e descongelar são atalhos de mudar de sítio: para o congelador e para o frigorífico da casa. As duas primeiras que se podem usar ficam à vista, a primeira em destaque; as outras ficam em "Mais", com "Deitar fora" no fim, a vermelho. Sem rede, a que fica à vista é "Pôr na lista", a única que funciona. "Gastar outra quantidade" e "Comprar outra quantidade", também em "Mais", pedem quanto, numa unidade do produto; comprar pede também a validade e o sítio, já com os da regra (o sítio do código, se ele disser como se arruma), que se podem mudar. Escolher outro sítio propõe a validade do tipo de armazenamento dele: comprar para o congelador é comprar congelado.
   - **Tocar num lote** (cada linha tem uma seta, e o título dos lotes lembra que se tocam) abre o painel desse lote: as mesmas ações, só sobre ele, e "Editar" (validade, data de compra, loja ou origem, embalagem, nota e, numa família, o produto). Gastar primeiro o Pingo Doce, em vez do Continente que a ordem de uso escolheria, é tocar no lote dele.
   - **A ficha de um pai** mostra o total da família e os lotes de todas as variedades, cada um com o nome da sua; os do próprio pai dizem "Variedade desconhecida". As ações da ficha tiram da família, e comprar cria um lote no pai.
3. **Código desconhecido** (precisa de rede):
   1. a app pede a sugestão ao [Open Food Facts](open-food-facts.md) e mostra o nome, a marca, a embalagem e a imagem;
   2. pergunta "Que produto é?". Pesquisa-se nos produtos genéricos, já com o nome sugerido, ou cria-se um novo;
   3. um produto novo pede só o nome genérico (sem a marca), a categoria ou o pai, a dimensão, a localização e os dias de validade. A categoria e o pai preenchem os outros campos, e a localização e a validade mostram de onde vêm. Uma categoria que ainda não existe cria-se ali (ver [Criar onde se escolhe](#regras-comuns)). O resto completa-se depois, na web;
   4. a app cria o código com a marca e a embalagem sugeridas, importa a imagem e volta ao passo 2, já com o produto.

**Decisões:**
- **Ler primeiro e escolher a ação depois,** com a última ação usada em destaque. O Grocy Android pede o modo (comprar, consumir) antes de ler. Aqui, arrumar cinco compras fora da lista é só ler, tocar, ler, tocar.
- **O Open Food Facts sem perguntar:** para um código desconhecido, a app pede logo a sugestão. Uma casa que não o queira desliga-o no servidor (`OPEN_FOOD_FACTS_ENABLED`).
- **Na web não há câmara:** escreve-se o código no campo, ou usa-se um leitor USB.

## 4. Gastar no dia a dia

A app abre no "Hoje", que tem duas partes:
1. **O que pede atenção.** É calculado a partir dos lotes, por isso também funciona sem rede:
   - **Passou a data:** lotes com a validade antes de hoje;
   - **A acabar o prazo:** lotes que expiram nos próximos dias;
   - **Falta em casa:** produtos abaixo do stock mínimo, e os de "manter sempre em casa" sem nenhum lote. Os arquivados não contam.

   Nos dois primeiros grupos, cada linha tem as ações gastar, deitar fora e abrir. No terceiro, tem "Pôr na lista".
2. **As refeições de hoje,** que vêm do plano e por isso precisam de rede. Tocar numa receita leva ao percurso 5.

A Despensa mostra os produtos com stock, com pesquisa e filtros por localização e por categoria. Tocar num produto abre a mesma ficha do percurso 3. No catálogo, tocar num produto também abre a ficha, e "Editar" abre o formulário.
- **Secções pela categoria raiz,** com o cabeçalho fixo ao deslizar: as mesmas da lista de compras.
- **O filtro de categoria aceita qualquer nível:** "Tubérculos" mostra tudo o que está por baixo. É um chip com a categoria escolhida, ao lado das localizações, que abre a árvore das categorias; uma fila de chips crescia com cada categoria nova.
- **A pesquisa encontra também as categorias:** "tubérculos" mostra as batatas.
- **Um pai** é uma linha com o total da família, que se abre para mostrar as variedades com stock.

**Decisões:**
- **Sem a árvore indentada:** com quatro níveis, um telemóvel deixava de se ler. A raiz arruma, e o filtro desce aos níveis de baixo.
- **Tocar num lote, e não mudar a ordem de uso:** a ordem de uso fica a mesma em todo o lado. Para usar outro lote, toca-se nele. Corrigir um lote registado mal é editá-lo, e não gastar e voltar a comprar.
- **Produtos sem código** (a fruta, os legumes da horta) criam-se no catálogo e entram em casa pela ficha, com "Comprar outra quantidade": 2 kg de courgettes de uma vez, com a validade. Sem stock, só aparecem na Despensa com "Também sem stock".
- **O catálogo abre a ficha, e não o formulário:** o que se faz mais vezes a um produto é ver quanto há e mexer no stock. Editar fica a um toque, no "Editar" da ficha.
- **O "Hoje" como ecrã inicial:** abrir na Despensa mostrava uma lista com 200 produtos, que não diz o que fazer.
- **Os dias de aviso** são uma definição da casa, com 5 por omissão, como no Grocy. São da casa e não de cada pessoa, porque a despensa é a mesma para todos.
- **Os dois tipos de validade:**
  - se passou a data limite (`use_by`), a ação em destaque é "Deitar fora";
  - se passou o "consumir de preferência antes de" (`best_before`), a app pergunta "Ainda está bom?" e mostra gastar e deitar fora com o mesmo peso.
- **O botão rápido gasta o que normalmente se acaba de uma vez:**
  - num produto contado à unidade, 1 unidade (1 ovo, 1 iogurte);
  - nos outros, 1 embalagem (o pacote de leite, o frasco), com a definição de embalagem do servidor (ver [Consumir](stock.md#consumir-e-deitar-fora)): o `packQty` do código do lote, ou o lote inteiro se não tiver código;
  - o botão diz quanto gasta ("Gastar 1 L").

## 5. Cozinhar uma receita

1. Abre-se a receita a partir do "Hoje" ou do Plano, com as porções e a refeição do plano, ou das Receitas, com as porções da receita. As Receitas são cartões com a fotografia (ou a inicial num fundo de cor, sem ela), o tempo, as porções e "tens tudo" ou quantos faltam: duas colunas no telemóvel, e as que couberem num ecrã largo.
2. Os ingredientes aparecem [escalados](receitas.md#escalar), cada um com o seu estado: chega, não chega (com quanto há), q.b. ou "só ver se há". Mudar as porções recalcula tudo.
3. Enquanto a receita está aberta, o ecrã não se apaga.
4. Se faltar algum ingrediente, "Pôr na lista o que falta" acrescenta-o à lista que se escolher.
5. Um ingrediente genérico ("Arroz") diz de que variedade vai tirar, pela ordem de uso ("do agulha"), e deixa escolher outra com stock.
6. "Cozinhei" desconta logo e mostra "Descontado · Desfazer". Aberta a partir de uma refeição, a receita fica ligada a ela, que passa a estar [feita](plano.md#refeições-feitas). Aberta pela lista, se estiver no plano de hoje numa refeição por fazer, a app pergunta "É o almoço de hoje?".
7. Se o servidor responder que faltava stock (`missing`), a app avisa ("O stock dizia que não havia 200 g de farinha") e mostra "Acertar" em cada produto, sem obrigar.
8. Se a refeição já foi feita, a receita diz por quem e quando ("A Ana fez o almoço às 13:10"), e "Cozinhei" pergunta antes de cozinhar outra vez. Essa vez desconta, mas não marca nada.

**Decisões:**
- **"Pôr na lista o que falta"** cria itens manuais só com o que falta para esta receita. É diferente do [o que falta](lista-de-compras.md#o-que-falta), que olha para o plano todo.
- **O "feito" vem do "Cozinhei":** não há outro botão. Desfazer o "Cozinhei" desmarca a refeição, e uma refeição feita deixa de contar para o [o que falta](lista-de-compras.md#o-que-falta). Assim, uma receita cozinhada hoje não volta à lista.
- **Duas pessoas a cozinhar a mesma refeição:** a segunda é avisada antes. Se as duas carregarem ao mesmo tempo, o servidor só liga uma (`409 meal_already_done`), e a app mostra o mesmo aviso.
- **Escrever receitas:** o formulário (ingredientes com produto, quantidade, unidade, secção e regra de stock) desenha-se para a web. No telemóvel também funciona, mas lá serve sobretudo para ler e cozinhar.
- **Um ingrediente tem sempre produto:** se o produto ainda não existe, cria-se no próprio formulário da receita (ver [Criar onde se escolhe](#regras-comuns)). Um ingrediente só com texto não contava para a disponibilidade, nem para o "Cozinhei", nem para o "Pôr na lista o que falta". O detalhe ("maduro", "da horta") vai na nota do ingrediente.
- **A variedade escolhe-se ao cozinhar, e não ao planear:** a receita no plano fica genérica. Fixá-la no plano repetia a escolha em todas as voltas da rotação, e o "o que falta" mandava comprar arroz agulha com basmati em casa. É ao cozinhar que se sabe qual está aberto.

## 6. Planear a semana e encher a lista

1. O Plano mostra a semana, de segunda a domingo, por dia e por refeição (o [plano resolvido](plano.md#o-plano-de-uma-data)). As refeições alteradas só nesse dia aparecem assinaladas, e as feitas dizem quem as fez. Desliza-se para mudar de semana. Num ecrã largo, a semana é uma grelha, com as refeições nas linhas e os dias nas colunas, e hoje em destaque; uma refeição vazia é só um "+", que se destaca ao passar o rato, em vez de "Nada planeado" catorze vezes. No telemóvel, fica um cartão por dia.
2. Tocar numa refeição dá três opções: mudar só neste dia, saltá-la (jantar fora) e, se já tiver sido alterada, voltar à rotação.
3. A rotação edita-se à parte, numa grelha com as semanas do ciclo (A, B…), os dias e as refeições. Uma rotação nova ("Verão, a partir de 7 de junho") fecha sozinha a anterior.
4. Na lista, "Atualizar com o que falta" pergunta "Até quando?" e mostra um resumo: "5 novos, 2 atualizados, 1 retirado".
5. Os itens automáticos aparecem assinalados. Mudar-lhes o produto ou a quantidade passa-os a manuais.

**Decisões:**
- **"Até quando?":** 7 dias por omissão, como no servidor, com os atalhos "1 semana" e "2 semanas" e um calendário. Com compras semanais, um "dia habitual das compras" dava o mesmo.
- **"Só neste dia" vem primeiro:** a rotação muda-se na grelha, para não se alterarem todas as semanas B sem querer.
- **A grelha precisa de largura,** porque pode ter 8 semanas × 7 dias × 4 refeições. Num ecrã largo mostra as semanas todas; num estreito (o telemóvel), um dia de cada vez.
- **Só as quantidades:** um item automático mostra quanto falta, quanto a lista já cobre e quanto comprar. Dizer para que refeição é ("para a lasanha de quinta") obrigava a mudar o servidor, e fica para depois.

## 7. Primeira utilização

**No Android:**
1. Escreve-se o endereço do servidor, e a app pergunta-lhe se ainda falta configurá-lo (`GET /setup`).
2. **Casa nova:** a app pede o código de configuração e explica onde o encontrar (nos logs do servidor). Pede também o nome de utilizador, o nome e a password. Depois do [setup](autenticacao.md#primeiro-utilizador), entra sozinha.
3. **Casa que já existe:** entra-se com o utilizador e a password. O nome do dispositivo vem preenchido com o modelo do telemóvel ("Pixel 8") e pode mudar-se.
4. A primeira sincronização descarrega tudo, e a app mostra o progresso.
5. Numa casa vazia, a app propõe "Preparar a casa", com sugestões que se podem desmarcar:
   - as refeições do dia (Pequeno-almoço, Almoço, Lanche, Jantar), que o servidor não cria (ver [Refeições do dia](plano.md#refeições-do-dia));
   - as localizações (Frigorífico, Congelador, Despensa), cada uma com o seu tipo de armazenamento;
   - as lojas e a primeira lista.

   Este passo pode saltar-se.
6. No fim, abre o "Hoje".

**Na web:** é igual, mas sem o endereço, porque a app é servida pelo próprio servidor. É isso que permite o cookie `SameSite=Strict` (ver [Cookie da sessão web](autenticacao.md#cookie-da-sessão-web)).

**As outras pessoas:** quem já tem conta cria a conta de outra pessoa em Definições → Pessoas, com uma password inicial que lhe dá. A pessoa muda-a depois, se quiser.

**Token revogado:** a app volta ao ecrã de entrada sem apagar nada, nem o que falta enviar. Depois de se entrar outra vez, envia-o.

**Decisões:**
- **Uma só casa na v1:** uma pessoa em duas casas tem uma conta em cada uma, e cada casa pode estar noutro endereço (ver [Casas e utilizadores](arquitetura.md#casas-e-utilizadores)). Ligar a app a várias casas fica para depois.
- **HTTPS obrigatório** nas versões normais da app; HTTP só nas de desenvolvimento. O token do telemóvel não expira, por isso não pode passar em claro.
- **A password inicial não se muda à força:** obrigar exigia uma coluna e uma regra novas no servidor, e numa casa de 3–4 pessoas não compensa.

## Fica para depois

- **Notificações das validades** ("3 produtos expiram amanhã"), geradas no telemóvel a partir dos lotes.
- **Dia habitual das compras,** para sugerir o "Até quando?".
- **Para que refeição é** um item automático.
- **Várias casas na mesma app.**
