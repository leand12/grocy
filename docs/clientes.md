# Clientes

A app Android e a app web são o mesmo código, em Compose Multiplatform com Material 3. Os percursos, a navegação e o que cada ecrã faz estão em [fluxos.md](fluxos.md). Este documento descreve a forma do código, os dados e o ambiente.

## Módulos

| Módulo | O que tem | Alvos |
|---|---|---|
| `shared` | O formato do JSON da API, as quantidades, os preços, a conversão de unidades e o relógio da sincronização | JVM, Android e Wasm |
| `client-data` | Os dados, sem ecrãs: a API, a sessão, a casa guardada e a sincronização | JVM, Android e Wasm |
| `client` | Os ecrãs e os ViewModels | Android e Wasm |
| `androidApp` | Só o arranque no Android: a Activity, o manifesto e o ícone | Android |

- **Dois módulos para o Android:** o [AGP 9](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html) já não aceita o plugin do Kotlin Multiplatform e o da aplicação Android no mesmo módulo. O `client` usa o plugin de biblioteca KMP (`com.android.kotlin.multiplatform.library`), e o `androidApp` empacota-o.
- **Os dados à parte dos ecrãs:** o `client-data` não depende do Compose, por isso compila também para a JVM. É assim que os testes do servidor o põem à prova contra o servidor verdadeiro (ver [Testes](#testes)).
- **O formato do JSON está no `shared`:** os DTOs (`@Serializable`) estão aí, e o servidor só tem as funções que os constroem a partir dos records do jOOQ (`*Mapping.kt`). Se um campo mudar, o cliente deixa de compilar, em vez de falhar já instalado.
  - Ficaram nos mesmos pacotes do servidor (`catalog`, `stock`…), para o código do servidor os continuar a ver sem imports novos.
  - Como estão noutro módulo, o Kotlin não faz smart cast às propriedades deles; no servidor, copiam-se primeiro para uma variável local.

## Dados

- **Leituras:** os dois clientes recebem as tabelas sincronizadas pelo `GET /sync` (ver [Pull](lista-de-compras.md#pull)).
  - No Android ficam no Room, e é isso que permite a lista sem rede e o stock à vista sem rede.
  - Na web ficam em memória e perdem-se ao fechar o separador. O `/sync` já aceita o cookie da sessão web.
  - Os ecrãs leem sempre da mesma interface, por isso o "Hoje", as validades e o último preço calculam-se da mesma maneira nos dois.
- **Escritas:**

| | Android | Web |
|---|---|---|
| Listas e itens | Room e outbox, e depois `POST /sync/push`; sem rede, o WorkManager envia quando a rede voltar | `PATCH` pela API |
| Stock, arrumar e cozinhar | A API, e depois um pull | Igual |
| Receitas e plano | A API, sem cache | Igual |

- **Porquê assim:** há uma só maneira de ler os dados. A alternativa, a web pedir à API ecrã a ecrã, eram dois caminhos de leitura para manter.

### Como a casa fica guardada

- **Uma `House` em memória:** as tabelas sincronizadas, indexadas pelo id, com o cursor do último pull. Os ecrãs leem-na, e as contas fazem-se em Kotlin sobre ela.
- **Cada pull aplica-se de uma vez:** primeiro no disco, numa só transação, e depois na `House`. Nunca se vê meio pull.
- **No disco, o JSON da API:** o Room (o Room 3, `androidx.room3`, que corre no Android e na JVM) tem uma tabela `synced_row` (entidade, id e JSON) e uma `meta` com o cursor. Não há uma tabela por entidade.
  - As contas fazem-se em Kotlin e não em SQL, por isso as tabelas tipadas não trariam nada.
  - Um campo novo no servidor não obriga a migrar a base do telemóvel.
  - Se o JSON guardado deixar de ser legível por uma versão nova da app, muda-se o `FORMAT` do `RoomRowStore`: a casa é esquecida e o pull seguinte descarrega tudo.
- **As alterações por enviar** ficam na tabela `outbox` e aplicam-se por cima da casa do servidor, com as regras do servidor: ganha o HLC maior grupo a grupo, remover ganha a editar, e um item aplicado ao stock fica congelado (`LocalChanges.kt`). Depois de cada pull, o que ainda está na outbox volta a ficar por cima, até o servidor o receber.
- **Migrações:** a outbox só existe no telemóvel, por isso uma versão nova da app nunca apaga a base.
  - Mudar as tabelas do Room sobe a versão (`HouseDatabase.VERSION`) e leva uma migração: automática (`autoMigrations` no `@Database`) quando o Room consegue, ou escrita à mão em `HOUSE_MIGRATIONS`.
  - O esquema de cada versão fica no git, em `client-data/schemas`. O Room escreve-o ao compilar, e é dele que os testes partem.
  - `HouseMigrationsTest` cria uma base de cada versão, com linhas na casa e na outbox, migra-a até à atual e confirma que o esquema é o esperado e que nada se perdeu. Uma versão nova sem migração faz falhar este teste.
  - A versão 2 é a primeira com migrações. As anteriores eram de desenvolvimento e apagam-se; o pull seguinte descarrega tudo.
  - A versão 3 também apaga a base das versões anteriores, com a outbox. A hierarquia do catálogo veio com uma base nova no servidor, e o que estava por enviar era de uma casa que já não existe. É a única exceção: a partir da 3, volta a valer a regra das migrações.
  - Um campo novo no JSON não é uma mudança nas tabelas: não precisa de migração (ver o `FORMAT`, acima).
  - O `FORMAT` 2 veio com a V10 do servidor: as regras guardadas podiam ser de uma categoria, e agora o produto é obrigatório. A outbox fica, porque o JSON dela continua legível.
  - O `FORMAT` 3 veio com a V11: os lotes guardados apontavam para uma localização, e agora têm o sítio, que é obrigatório.
- **Na web,** o `MemoryRowStore` faz o mesmo papel, só em memória.
- **Os dados de uma casa são uma casa:** entrar noutro servidor esquece a casa guardada. Terminar a sessão, ou ter o token revogado, não apaga nada.

### Sincronização

- **Quem a pede:** o `SyncRunner`, ao arrancar, ao voltar à app, depois de cada alteração no telemóvel e quando a rede volta. Corre uma de cada vez, e os pedidos que chegam a meio juntam-se num só: riscar dez itens seguidos não faz dez pushes.
- **Sem rede:** o push falha e fica pedido ao WorkManager, que sincroniza quando a rede voltar, mesmo com a app fechada.
- **O relógio:** o nó do HLC é o id do token. O relógio regista os carimbos que vêm em cada pull, por isso uma alteração feita depois de ver outra ganha-lhe, mesmo num telemóvel com a hora atrasada.
- **Na web,** cada escrita vai à API e é seguida de um pull. Não há outbox.
- **Ao voltar à app** (no Android, vindo de outra app; na web, ao separador), faz-se um pull (`SyncOnReturn`). Assim, quem pega no telemóvel vê o que os outros mudaram sem ter de pedir, e sem tempo real (ver [Offline](arquitetura.md#offline)).
  - As refeições do "Hoje", o Plano e as Receitas, que vêm da API, leem-se outra vez cada vez que o ecrã fica à vista (`WhileVisible`).
  - A Lista sincroniza de 30 em 30 segundos só enquanto está à vista. Com a app escondida, para.
- **Puxar para baixo** o "Hoje", a Despensa, a Lista, o Plano ou as Receitas envia a outbox, faz um pull e depois lê outra vez o que o ecrã pede à API (`PullRefresh`). Uma falha fica num aviso. Na Lista, não é o "Atualizar com o que falta", que continua a ser o botão.

### Sessão

- **No telemóvel,** a sessão guardada tem o servidor, o utilizador, o token e o id dele. Com token, a app abre logo na casa guardada, mesmo sem rede, e faz um pull em segundo plano.
- **Na web,** quem decide é o cookie: ao abrir a página, `GET /auth/me` diz se já se entrou.
- **Um token recusado** (`401` sem corpo) leva de volta ao "Entrar", com o utilizador preenchido e o aviso de que a sessão terminou. Um `401` com corpo é um erro da API, como uma password errada.
- **"Preparar a casa"** só se propõe logo a seguir a entrar, e só numa casa vazia: sem produtos, sem lojas, sem listas e sem refeições do dia. Ao abrir a app outra vez, já não aparece.
  - As categorias sugeridas são uma só escolha, porque são muitas, e os produtos básicos outra, que só se marca com as categorias, porque cada produto aponta para a sua. A casa vazia pode já ter categorias (alguém as criou no catálogo antes de haver produtos); nesse caso não se sugere nenhuma das duas, porque os nomes são únicos. Estão em `SuggestedCategories.kt`, cada produto dentro da sua categoria, com os nomes em ficheiros de resources à parte (`suggested_categories.xml` e `suggested_products.xml`). O `Sync.prepare` cria-os pela ordem da árvore: a categoria, os produtos dela e depois as filhas. A conversão para unidades de um produto vai a seguir a ele (ver [As categorias sugeridas](fluxos.md#as-categorias-sugeridas)).

### Preferências do aparelho

O que depende do ecrã, e não da pessoa nem da casa, fica no aparelho (`DevicePreferences`): para já, a vista das Receitas (grelha ou lista).
- **No telemóvel,** num DataStore à parte da sessão (`preferences`), sem cifra, porque não é segredo.
- **Na web,** no `localStorage` do browser. Numa janela privada, ou com os dados do site bloqueados, pode falhar: aí vale a de omissão, e a escolha dura até fechar a página.
- **Não vão para o servidor,** nem nas definições da pessoa: a mesma pessoa pode querer a lista no telemóvel e a grelha no computador.

## Formulários

As regras de guardar estão em [fluxos.md](fluxos.md#regras-comuns). No código:
- **Esperar pela rede** (ver [Regras comuns](fluxos.md#regras-comuns)), em `ui/Forms.kt`:
  - **A roda num botão:** `BusyContent` serve qualquer botão (o texto, ou o ícone e o texto, ficam lá com `alpha` 0, e a roda por cima); `BusyButton` é o botão cheio, e o `SaveButton` usa-o. A roda numa linha é o `BusyIcon`, do tamanho do ícone que substitui (24 dp, 40 dp no lugar de uma imagem, 18 dp num chip).
  - **Só no que se tocou:** nas operações de stock, `StockActions.running` diz em que se tocou (a ação de um botão da ficha, o lote de uma linha, o sítio, a embalagem, o lote e a ação de um alerta do "Hoje", o batch no histórico). Noutros ecrãs, `rememberTapped` guarda o botão tocado e esquece-o quando o `busy` volta a false, para o pedido seguinte, de outro botão, não pôr a roda no sítio errado.
  - **Fechar quando acaba:** `rememberCloseWhenDone` devolve o que se chama em vez de fechar um painel ou uma pergunta. Sem nada a correr, fecha logo; com um pedido a correr, espera que ele acabe. Lê o `busy` de quem corre o pedido (um `StateFlow` do ViewModel ou do `StockActions`), e não o do estado do ecrã, que só vê o pedido começar um frame depois e fechava o painel antes de tempo.
- **Um só estado para os avisos:** `Messages`, criado no `App`. Cada ecrã desenha-o no seu `Scaffold`, para o aviso ficar por cima do botão de ler, mas o aviso de um formulário que fecha corre no âmbito da app (`Messages.show`). Assim, "Produto «Arroz» guardado." aparece no ecrã para onde se volta. Na Despensa com a ficha ao lado, aparece só na ficha.
- **Por guardar:** cada formulário compara o que está no ecrã com o que leu, ou com o que gravou da última vez. É isso que liga o "Guardar" e que pergunta "Descartar alterações?" ao sair, tanto pela seta como pelo voltar do sistema (`NavigationBackHandler`). Na web, o "Para trás" do browser ainda não pergunta: a ligação ao histórico (`bindToNavigation`) muda de ecrã antes de o formulário saber.
- **Criar onde se escolhe:** o painel que escolhe um produto acaba em "Criar «…»", com o texto da pesquisa, quando nenhum produto tem esse nome (numa variedade, o nome com o da família, "Licor café"); o campo da categoria acaba em "Nova categoria…". Abrem os formulários que já existem (`NewProductSheet`, o do código desconhecido sem código, e `CategorySheet`), e o que se cria volta escolhido a quem o pediu. Está nos ingredientes de uma receita, ao associar um item em texto livre da Lista, e na categoria do produto (no formulário e no produto novo de um código).
- **O teclado não tapa o campo:** no Android, a app desenha por baixo das barras do sistema (`enableEdgeToEdge`), e assim o `adjustResize` já não encolhe a janela. Por isso, a área dos ecrãs, no `App`, acaba acima do teclado (`imePadding`), descontando a barra de baixo, que fica tapada. Assim, o campo leva o cursor para a parte visível à medida que se escreve. Antes, o cursor ficava por baixo do teclado na última linha da preparação de uma receita.
- **Os painéis com formulário** (a categoria, a rotação) perguntam também antes de fechar com alterações: arrastar para baixo, tocar fora, voltar ou "Cancelar".
- **Os menus de escolha** têm pelo menos a largura do campo que os abre. Por si, o menu mede-se pelo conteúdo, e só com "Nenhuma" ficava mais estreito do que o campo.
- **Esconder campos tem uma só forma** (`Expander`): o título a verde, com a seta para baixo, e os campos por baixo. Um campo com erro lá dentro deixa-o aberto. Serve as "Mais opções de conservação", a descrição do produto, as instruções da embalagem de um código, as instruções do rótulo de um lote e o prazo do rótulo ao abrir. A primeira versão da conservação tinha três formas (esta, um chip que abria campos e um botão de texto que os revelava), e não se percebia que eram a mesma coisa.
- **Um sim ou não é uma caixa** (`CheckRow`): a caixa e o texto, com o toque em toda a linha, como "Dispensar o lembrete deste lote" e "Acabou de descongelar por completo". Um chip lia-se como um filtro, e não como uma resposta que se grava.
- **Os campos em markdown** (a preparação de uma receita e a descrição de um produto) têm por cima uma barra com o título, o negrito, o itálico, a lista com pontos e a lista numerada (`MarkdownField`). Assim, quem escreve não tem de decorar o markdown. A barra só tem o que o `MarkdownText` mostra: as ligações ficam de fora, porque só se mostra o texto delas. Com um teclado, Ctrl+B e Ctrl+I também servem. O texto de ajuda com a sintaxe ("**negrito**, listas com - ou 1.") saiu, porque os botões já a dizem.
  - **O negrito e o itálico** envolvem o que está escolhido, ou a palavra do cursor, e o mesmo botão tira-os. Sem palavra, deixam as marcas vazias com o cursor no meio. Numa escolha com várias linhas, cada linha leva as suas marcas, depois do início da lista: o markdown não junta o negrito de duas linhas.
  - **O título e as listas** põem-se no início das linhas escolhidas, ou da linha do cursor, e trocam o que lá estava; se já forem todas desse tipo, tiram-no. A lista numerada conta a partir do item numerado logo acima, porque o `MarkdownText` mostra o número escrito.
  - **O Enter num item de lista** começa o seguinte com o mesmo marcador, ou com o número seguinte, e os itens numerados de baixo passam um número à frente. Num item vazio, a lista acaba: o marcador sai, como nos editores de texto. Num título, ou fora de uma lista, é só a mudança de linha.
  - **"Ver como fica"**, o olho à direita da barra, troca o campo pelo texto como vai aparecer (`MarkdownText`), na mesma caixa e com a mesma altura; ligado, tem fundo. Tocar no texto volta a escrever. Assim vê-se o resultado sem guardar e abrir a receita.
  - As regras estão em `MarkdownEditing.kt`, no `client-data`, para se testarem na JVM.

## Ler códigos

- **No Android,** o CameraX com o leitor do ML Kit, com o modelo incluído na app: lê sem rede e sem os serviços do Google Play. Lê as barras das embalagens (EAN, UPC, Code 128, Code 39 e ITF), os QR codes e os Data Matrix.
- **O código de cada imagem** (`pickCode`, no `client-data`, com testes):
  - **as barras ganham:** numa embalagem com as duas coisas, o QR code costuma ser publicidade;
  - **um código da GS1** (o GS1 Digital Link de um QR code, `https://…/01/05601234567890/10/L42`, ou o texto de um Data Matrix da GS1) dá o número das barras, sem o lote nem a validade. O GTIN fica com o comprimento que as barras dão (8 no EAN-8, 12 no UPC-A, 13 no EAN-13), e um algarismo de controlo errado não conta. Assim, a mesma embalagem dá o mesmo código pelas barras e pelo QR code, e o Open Food Facts encontra-o;
  - **outro texto num QR code** usa-se como vem, se couber num código (até 64 caracteres, sem espaços) e não for um endereço. Os endereços que não são da GS1 são publicidade, e a câmara continua a ler;
  - **outro texto num Data Matrix** não se usa: quase sempre é o lote impresso na lata.
- **Escrever o código:** o ecrã de ler tem também um campo para o escrever à mão, para um código estragado. Sem a permissão da câmara, fica só o campo.
- **Em casa** (`Catalog.lookup`), o botão aparece em todos os ecrãs menos na Lista, que tem o seu. Com rede, a app pergunta ao servidor (`GET /barcodes/{code}`), que pode conhecer um código que o telemóvel ainda não recebeu; sem rede, ou se a rede falhar a meio, procura no telemóvel. Um código conhecido abre a ficha do produto, e "Comprar" compra a embalagem lida.
- **Na Lista,** procura primeiro no telemóvel, que é instantâneo, e só um código desconhecido vai ao servidor. Um código conhecido abre o painel do preço, já com o último preço nessa loja, calculado no telemóvel a partir dos lotes (`House.lastPrice`). O preço escreve-se pela embalagem da marca lida ou por kg, litro ou unidade (`PriceField`, ver [Regras comuns](fluxos.md#regras-comuns)). A linha riscada mostra-o sempre por embalagem. Se o código for de uma variedade e a lista só tiver o pai, o item do pai passa para a variedade (ver [Grupos de campos](lista-de-compras.md#grupos-de-campos)). Os itens agrupam-se pela categoria raiz.
- **Código desconhecido, com rede** (`IdentifySheet`): a app mostra a sugestão do [Open Food Facts](open-food-facts.md) e pergunta "Que produto é?".
  - A pesquisa começa no nome sugerido e mostra os produtos com mais palavras dele (de 3 letras ou mais), contando nas variedades com o nome da família: "Leite meio-gordo" encontra primeiro o "Leite › Meio-gordo".
  - Escolher um produto junta-lhe o código, com a marca e o `packQty` sugeridos; o `packQty` só fica se a dimensão do produto for a da embalagem, porque vem em g ou ml.
  - Criar pede o nome genérico, a categoria ou o pai e a dimensão. Ao escolher o pai, o nome perde o dele no início: o "Leite meio-gordo" sugerido passa a "Meio-gordo" em "Leite". A conservação começa na sugestão da categoria ou no perfil do pai. A unidade de visualização segue a embalagem. A ficha completa permite editar os lembretes e as instruções por código.
  - Enquanto se junta o código, a roda aparece no botão "Criar" ou na linha do produto escolhido, e o resto do painel fica desativado (ver [Formulários](#formulários)).
  - A imagem da embalagem importa-se se o Open Food Facts a tiver e se não se desmarcar. Se a importação falhar, o código fica na mesma.
  - Não se espera pela imagem: o servidor vai duas vezes ao Open Food Facts (o produto e a imagem), e a pergunta seguinte não precisa dela. A importação corre no scope da app, para não parar quando o painel fecha. O produto aparece sem foto, e ela chega na sincronização seguinte.
  - Se outra pessoa juntou o mesmo código entretanto (`409 barcode_taken`), fica o produto dela.
  - Depois, em casa abre a ficha; na Lista, o painel do preço.
- **Código desconhecido, sem rede:** na Lista, fica como texto livre riscado (ver [fluxos.md](fluxos.md#1-na-loja-sem-rede)); em casa, a app diz que é preciso rede.
- **Na web** não há câmara (ver [fluxos.md](fluxos.md#3-ler-um-código)): escreve-se o código no campo da barra lateral, ou no que o botão de ler abre num ecrã estreito (`CodeField`), e segue-se como em casa.

## Arrumar

- **Antes de aplicar,** envia a outbox e faz um pull, para o servidor ver os mesmos itens nas mesmas versões. Com `409 list_changed`, sincroniza e tenta outra vez; só avisa se os itens riscados já não forem os mesmos (`PutAway`).
- **O aviso do texto livre** mostra os itens em texto livre riscados de todas as listas, e "Arrumar" leva os ids deles. Se, depois do pull, houver texto livre riscado fora desses (outra pessoa riscou-o entretanto), não se arruma, e a app diz que a lista mudou: o aviso seguinte já o mostra.
- **"Desfazer"** está no aviso que aparece ao arrumar. Para desfazer mais tarde, há o histórico (ver [Stock](#stock)).

## Hoje

O ecrã inicial (docs/fluxos.md, percurso 4).
- **O que pede atenção** calcula-se no cliente a partir dos lotes (`House.attention`), por isso também funciona sem rede:
  - limites de segurança ou instruções em horas ultrapassados, com acesso ao lote e ao registo de desperdício,
  - «Verificar» para condições por confirmar, lembretes no próprio dia e preferências ultrapassadas,
  - «A acabar o prazo» para os rótulos e instruções dentro dos dias de aviso da casa,
  - «Falta em casa» para produtos abaixo do mínimo utilizável, incluindo os de presença que se quer manter,
  - os produtos arquivados não contam.
- **Com pelo menos 900 dp livres**, as refeições e "Falta em casa" ficam numa segunda coluna. O contador da primeira conta só os lotes. Num ecrã estreito, conta também o que falta.
- **Hoje é o dia do telemóvel,** que está na casa. O servidor usa o fuso da casa (`TIME_ZONE`) para as datas que grava.
- **As ações de cada lote** usam esse lote: gastar tira o que o botão rápido mostra; deitar fora tira o lote inteiro, que é o que se faz a um iogurte estragado; abrir abre uma embalagem. "Pôr na lista" funciona sem rede.
- **As refeições de hoje** vêm do plano resolvido (`GET /meal-plan`), com os nomes das refeições do dia e das receitas, por isso precisam de rede. Leem-se ao abrir o separador e quando a rede volta. Tocar numa receita abre-a com as porções da refeição (ver [Receitas](#receitas)).

## Receitas

A lista de receitas e a receita aberta (docs/fluxos.md, percurso 5). Não ficam no cliente, por isso precisam de rede.
- **A lista** lê as receitas e as [categorias](receitas.md#categorias) de uma vez, e a pesquisa e os filtros fazem-se no cliente, sobre o que leu (`recipeSections`, no `client-data`, com testes). O Plano usa a mesma função no painel que escolhe a receita de uma refeição.
- **As duas vistas são a mesma grelha** (`LazyVerticalGrid`): a lista é uma grelha de uma coluna, com a largura de leitura. Assim, a pesquisa, os filtros e os cabeçalhos fixos das secções são os mesmos nas duas. Na grelha, o cabeçalho alinha com o texto dos cartões. A vista é uma [preferência do aparelho](#preferências-do-aparelho) (`recipes.view`).
- **A receita aberta mostra de onde veio:** o site do endereço, que abre no browser (`LocalUriHandler`). Só se abrem endereços http e https, e um sem esquema vai por https (`sourceLink`).
- **A disponibilidade vem do servidor:** a lista mostra o `missing` de cada receita ("tens tudo", "faltam 2"), e a receita aberta pede `/availability` para as porções escolhidas (ver [Disponibilidade](receitas.md#disponibilidade)). As regras ficam num só sítio.
- **As porções** começam nas da receita ou, a partir do "Hoje", nas da refeição do plano, e mudam com − e +, nunca abaixo de 1. As quantidades recalculam-se logo no cliente (`Quantity.scale`, como no servidor); o estado de cada ingrediente chega a seguir, num só pedido para vários toques seguidos.
- **Cada ingrediente** mostra a quantidade na unidade em que foi escrito ("0,5 L", "1 chávena"), ou "q.b.", e o estado: chega, só há X, não há, há (só ver se há, q.b. ou por presença) ou não conta.
- **Ingredientes genéricos:** num ingrediente com um pai, a receita diz de que variedade vai tirar (a primeira de `varieties` pela ordem de uso) e deixa escolher outra com stock. A escolha vai em `choices` ao cozinhar e fica só no ecrã (ver [Cozinhar](receitas.md#cozinhar)).
- **"Cozinhei"** desconta logo e mostra "Descontado · Desfazer". Se o servidor disser que faltava stock (`missing`), aparece "O stock dizia que não havia", com "Acertar" em cada produto; acertar não é obrigatório. Desfazer tira esse aviso.
- **"Pôr na lista o que falta"** escolhe a lista e acrescenta um item manual por produto que não chega (`House.shortfall`): com o que falta, somando as linhas do mesmo produto, ou sem quantidade em "só ver se há", q.b. e por presença. Os itens por arrumar de todas as listas, incluindo os do carrinho, contam para a quantidade. Um item sem quantidade conta como uma embalagem. Uma variedade cobre primeiro o que a receita pede dela e só o resto conta para o pai. A receita indica as listas onde já há itens e acrescenta apenas o que ainda falta, sem alterar os anteriores.
- **A refeição do plano:** aberta a partir do "Hoje" ou do Plano, a receita sabe a data e a refeição (`RecipeRoute`), diz que o "Cozinhei" a marca como feita e envia-as ao cozinhar. Aberta pela lista, procura no plano de hoje uma refeição por fazer com esta receita; se houver, o "Cozinhei" pergunta "É para esta refeição?". Se a refeição já foi feita, a receita diz quem a fez e a que horas, e cozinhar pergunta antes e vai sem a refeição. Um `409 meal_already_done` (duas pessoas ao mesmo tempo) lê outra vez a refeição e mostra quem a fez.
- **A preparação** está em markdown, como a descrição de um produto. A app mostra títulos, parágrafos, listas, negrito, itálico e o texto das ligações (`MarkdownText`), sem uma biblioteca.
  - **Os títulos** têm o tamanho do texto, mais carregados e com espaço por cima, para ficarem com os passos de baixo. Todos os níveis (`#` a `######`) são iguais: a barra só escreve `#`, e uma receita só precisa de um ("Massa", "Molho"). Não são maiores porque ficam sempre por baixo de outro título, "Preparação" ou o rótulo da descrição, e maiores passavam-lhe à frente. Na primeira versão, só o peso os distinguia do texto, e não se notavam.
- **O ecrã não se apaga** enquanto a receita está aberta: no Android, `keepScreenOn` na vista; na web, a Screen Wake Lock API, nos browsers que a têm.
- **Escrever receitas:** "Nova receita", no topo da lista, e "Editar", na receita aberta, abrem o mesmo formulário, que é igual no telemóvel e na web (estreito num ecrã largo). Os ingredientes ficam pela ordem do ecrã, com setas para a mudar. Cada um escolhe o produto por nome, entre os não arquivados. Se o produto não existe, "Criar «…»" abre o formulário curto de um código desconhecido (ver [Ler códigos](#ler-códigos)), já com o nome escrito e sem código nem Open Food Facts, e o produto criado entra como ingrediente. Cada ingrediente tem a quantidade, a unidade (as que convertem para o produto, a começar na de visualização), a secção, a nota e a regra de stock. Sem quantidade, é q.b. e vai sem unidade. Guardar envia a receita inteira (ver [Receitas e ingredientes](receitas.md#receitas-e-ingredientes)). Numa receita que já existe, as quantidades voltam da base para a unidade em que foram escritas. A categoria escolhe-se em chips, como a loja de um lote, com "Nenhuma" primeiro e "Nova categoria…" no fim, que cria uma no fim das que há e a deixa escolhida. Se não se conseguirem ler as categorias, o campo diz isso, e a receita guarda a que tinha.
- **Arquivar e apagar** ficam no fundo do formulário. Apagar pergunta antes, porque não se desfaz (ver [Regras comuns](fluxos.md#regras-comuns)). As arquivadas veem-se na lista com "Também arquivadas", para as reativar. Apagar uma receita que está no plano dá "Arquiva-a em vez de a apagar" (`recipe_in_use`).
- **Depois de escrever:** `Recipes.edits` sobe a cada receita gravada, arquivada ou apagada, e a lista e a receita aberta leem-se outra vez. Uma receita nova abre logo, no lugar do formulário; apagada, volta-se à lista.

## Plano

O plano da semana, as rotações e "Atualizar com o que falta" (docs/fluxos.md, percurso 6). O plano não fica no cliente, por isso precisa de rede (`Plan`).
- **A semana** vai de segunda a domingo, e cada semana é uma página: desliza-se, ou usam-se as setas, e cada página lê o seu plano resolvido (`GET /meal-plan`) quando aparece. O topo diz a semana do ciclo e a rotação ("Semana A · Inverno"), calculadas no cliente a partir das rotações (`weekOf`, como no servidor).
- **Cada dia mostra todas as refeições do dia,** também as que não têm nada planeado, para se poder planear uma só para esse dia. As alterações só nesse dia aparecem assinaladas, e hoje vem destacado.
- **O nome da refeição** fica numa coluna à esquerda num ecrã largo; num estreito, passa para cima das entradas, para um nome comprido ("Pequeno-almoço") não se partir a meio (`SlotRow`).
- **As refeições feitas** dizem quem as fez e a que horas ("Ana cozinhou às 13:10", "Cozinhaste às 13:10"), no Plano, no painel de cada refeição e no "Hoje" (`MealPlanCellDto.done`, ver [Refeições feitas](plano.md#refeições-feitas)).
- **Tocar numa refeição** dá as opções, com "Mudar só neste dia" primeiro: abrir a receita, saltar (uma alteração pontual sem entradas), voltar à rotação (só numa refeição alterada) e ver a rotação, aberta na semana do ciclo e no dia.
- **Escolher a refeição:** uma receita (por categoria, como nas Receitas, e com a pesquisa a partir de 8), com as porções a começar nas da receita, um produto (o iogurte ao lanche), procurado pelo nome e com a quantidade numa unidade que converta para ele, ou uma nota. O produto precisa da quantidade (ver [Entradas](plano.md#entradas)).
- **A rotação,** quando o ecrã dela tem pelo menos 720 dp de largura, é uma grelha com todas as semanas do ciclo, uma por bloco, com os dias em colunas e as refeições em linhas. Mais estreito, edita-se um dia de cada vez: a semana do ciclo (A, B…), o dia e as refeições. Nos dois, cada refeição muda em todas as voltas do ciclo e pode esvaziar-se.
- **As rotações** criam-se com o nome, as semanas do ciclo (1 a 8) e a segunda-feira em que começam; uma nova fecha a que estava ativa sem fim. Ao editar, escolhe-se também o último dia, e a app envia o dia seguinte, porque o `endsOn` é exclusivo.
- **"Atualizar com o que falta"** está na Lista e pergunta "Até quando?" (1 semana, 2 semanas, ou outro dia até 61 dias depois de hoje). No telemóvel, envia primeiro a outbox, para o servidor ver o que a lista já cobre, e depois faz um pull. Mostra quantos itens ficaram novos, atualizados e retirados, e assinala os novos e os que mudaram, até se fechar o resumo.
- **Porque um item automático tem aquela quantidade** ("falta 1,1 kg, a lista já cobre 37,5 g, a comprar 2 kg") vem da resposta do último "Atualizar" neste dispositivo, e fica só em memória. O servidor não o guarda, por isso noutro dispositivo, ou depois de abrir a app outra vez, o item diz só que é automático.

## Catálogo

Os produtos, as unidades, as categorias, as lojas, as refeições do dia e as categorias das receitas (docs/catalogo.md, docs/receitas.md). Está na barra lateral ou, num ecrã estreito, no menu do topo, e é o mesmo no Android e na web, com os formulários estreitos num ecrã largo.
- **Vê-se sem rede,** a partir da casa guardada; as refeições do dia e as categorias das receitas, que não vêm no pull, leem-se pela API (`NamedKind.fromApi`). Mudar precisa de rede (`CatalogEditor`), e um pull traz o resultado.
  - **As listas que vêm da API** distinguem "Ainda não há refeições." de "Não consegui ler as refeições.", com "Tentar outra vez", e, sem rede, dizem que se veem com rede; o mesmo nas categorias das receitas. Antes, uma leitura que falhava deixava a lista vazia, e parecia que não havia nenhuma. Juntar uma nova só se pode depois de lidas, porque vai para o fim delas.
  - **Cada refeição tem o número da posição** à esquerda, num círculo verde com as cores do ícone das raízes das categorias: a ordem delas é a do dia no plano, e o número lê-se de relance, também a reordenar.
  - Estes textos, e o de um separador vazio, vão num cartão (ver [Navegação](fluxos.md#navegação)).
- **Os produtos por categorias e por famílias:** uma secção por categoria, com o caminho ("Fruta e legumes › Legumes"), pela ordem da árvore, e "Sem categoria" no fim. Assim a categoria não se repete em cada linha, que mostra a unidade, o mínimo (ou "manter sempre em casa") e se o produto faz exceções ao que herda, na validade ou na arrumação. Cada pai abre as variedades por baixo, com a seta à direita e a mesma árvore da Despensa (ver [fluxos.md](fluxos.md#4-gastar-no-dia-a-dia)); a contagem ("2 variedades") saiu, porque a Despensa não a tem e a seta já diz que há. A pesquisa encontra o pai ou uma variedade, e uma variedade encontrada abre o pai.
- **A descrição do produto** raramente se usa, e com a barra de formatação ocupava muito espaço logo a seguir ao nome. Fica no fim de "O produto", fechada num `Expander` com o título "Descrição", e abre-se sozinha quando o produto já tem uma.
- **O formulário em secções:** "O produto" (nome, pai, categoria e, escondida no fim, a descrição), "Stock" (dimensão, maneira de contar, unidade, mínimo), "Conservação" (o perfil e os valores herdados) e, depois de criado, a imagem, os códigos de barras e as conversões. Num ecrã largo ficam em duas colunas: o produto e o que herda à esquerda, o stock e as embalagens à direita.
- **O formulário do produto** tem os campos do servidor, com o mínimo escrito na unidade de visualização. As unidades em que se pode mostrar são as que convertem para ele; a base da massa e do volume aparece como "Automático (g, kg)", porque passa sozinha a kg ou a L (ver [Regras comuns](fluxos.md#regras-comuns)). Um produto novo começa à unidade, e mudar a dimensão passa a unidade de visualização para a base da nova.
- **Variedade de:** escolhe-se o pai entre os produtos sem pai, da mesma dimensão e do mesmo modo. Numa variedade, a categoria some, a dimensão e o modo ficam os do pai, e as conversões do pai aparecem como herdadas. O campo do nome mostra o pai antes, a cinzento ("Licor › [Café]"), e a ajuda diz para escrever só o que a distingue. Escolher o pai tira-lhe o nome do início ("Arroz agulha" fica "Agulha"), e sair dele junta-o ("Café" fica "Licor café"), como no servidor ao apagar o pai (`nameForFamily`, no `shared`).
- **A categoria** escolhe-se num campo com o caminho ("Fruta e legumes › Legumes"), que abre a árvore das categorias, indentadas; o mesmo serve para a categoria de cima, no formulário da categoria, e para um produto novo de um código. Uma fila de chips com os caminhos crescia com cada categoria nova. No fim da árvore, "Nova categoria…" abre o formulário da categoria, e a que se criar fica escolhida. Num produto novo, a categoria preenche a dimensão, a unidade e o modo com as sugestões dela, que depois se podem mudar.
- O campo **Conservação** (no produto, "Perfil", dentro da secção "Conservação") partilha o mesmo painel na categoria, no produto, no código e ao identificar um código (`ProfileField`). Tem a forma dos valores herdados: o perfil, numa etiqueta de onde vem ("de Laticínios", "de Leite", "por omissão" ou "exceção"), e por baixo o que ele faz. Num produto já criado e sem pai, o perfil é dele, sem etiqueta: a categoria só o sugeriu ao criar. A seta aponta para o lado, porque abre um painel. O painel mostra os perfis todos, agrupados pelo tipo de armazenamento ao comprar, com o ícone de cada tipo, e começa em "Herdar" quando há de onde herdar. Escolher uma sugestão mantém o comportamento de herança ou cópia próprio de cada formulário. Ver [perfis](conservacao.md#perfis).
  - **Porquê a forma dos herdados, e não a do campo da categoria:** o perfil herda-se, como as linhas por baixo dele ("Onde se guarda"), e a etiqueta "de …" já é como a app diz de onde vem um valor. A primeira versão escrevia a origem no texto ("Da categoria · Embalado refrigerado") e abria um acordeão que escondia oito dos dez perfis.
- **Depois de criado,** o formulário passa a ser o do produto, com o aviso "«Arroz» criado" e o ecrã a descer até às embalagens, para lhe juntar os códigos de barras (com o conteúdo da embalagem na unidade de visualização) e as conversões ("60 g = 1 un", "1 pacote = 500 g"). O código diz como se guarda o que se compra com ele pelo campo **Conservação**, que segue o produto ou escolhe outro perfil: o saco de legumes congelados escolhe "Comprado congelado". Os chips "Arruma-se" (ambiente, refrigerado, congelado) saíram, porque diziam o mesmo que o perfil. Na lista, o nome da embalagem junta a marca, a descrição e o conteúdo com "·", e o perfil e as instruções vão ao lado, como detalhes. Num código que vai para o congelador, o conteúdo escreve-se na unidade base, como os lotes congelados se mostram; mudar passa o que está escrito para a outra unidade.
- **Um código novo procura-se no Open Food Facts** ao sair do campo do código, que preenche a marca e o conteúdo vazios e propõe importar a imagem depois de guardar (ver [Open Food Facts](open-food-facts.md#no-formulário-do-produto)). O conteúdo sugerido guarda-se exato, como o de um código que já existe quando não se mexe no campo.
- **Arquivar e apagar:** apagar um produto em uso é recusado (`409 product_in_use`), e a app sugere arquivá-lo.
- **As unidades da casa** são embalagens (sem dimensão) ou têm uma dimensão e quanto valem na unidade base. As do sistema veem-se, mas não se mudam.
  - **Agrupadas** em Massa, Volume, Contagem e Embalagens, cada uma com o nome e a abreviatura ("Quilograma (kg)") e, por baixo, quanto vale na base ("1 kg = 1 000 g", com os milhares separados por um espaço).
  - **As linhas que só se leem** (as do sistema, e todas sem rede) não respondem ao toque: um efeito de toque que não abre nada parecia uma avaria.
- **A ordem muda no modo Reordenar,** nas categorias, nas lojas, nas refeições do dia e nas categorias das receitas. O ícone das setas no topo ("Reordenar") abre-o: o topo passa a dizer "Reordenar", com o X à esquerda e "Guardar" à direita, e cada linha mostra as setas de subir e descer. Nesse modo, tocar numa linha não abre o formulário, e o "+" some.
  - **Guarda-se como um formulário:** as setas mudam a ordem só no ecrã, e "Guardar", que só fica ativo com alterações, grava de uma vez a posição de cada uma que mudou, diz "Ordem guardada." e sai do modo. Nas categorias, a ordem é a de cada grupo de irmãs, e grava-se mesmo que o ramo tenha fechado depois de se mexer nele. Sem rede, "Guardar" fica desligado.
  - **Sair com a ordem por guardar** (o X, o voltar do sistema ou outro separador) pergunta "Descartar alterações?", com o aviso dos formulários; descartar volta à ordem que estava. Como nos formulários, sair pela barra lateral ou pelo "Para trás" do browser ainda não pergunta.
  - **Porquê um modo:** as setas em todas as linhas tiravam espaço aos nomes, sobretudo no telemóvel, para uma coisa que se faz poucas vezes.
  - **Porquê guardar no fim:** cada seta gravava logo, e o modo fechava-se com um visto ("Concluído") que parecia confirmar, mas não confirmava nada. Cada toque esperava pelo servidor (dois pedidos por troca), e um engano só se desfazia com mais toques. Agora mover uma raiz da 14.ª posição para a 1.ª são 13 toques no ecrã e uma gravação.
  - **Cada separador diz para que serve a ordem,** num cartão por cima da lista: "As raízes são as secções da Lista e da Despensa, por esta ordem.", "Esta é a ordem das lojas ao registar uma compra.", "Esta é a ordem das refeições no plano." e "Esta é a ordem das secções nas Receitas.". Antes, só as refeições o diziam. As lojas não têm o número da posição, como as refeições: a ordem delas só arruma a escolha, e um número parecia uma preferência.
- **As categorias** veem-se em árvore. Cada ramo fecha-se e abre-se com a seta à direita, como as famílias dos produtos, e começa fechado, para a lista caber num ecrã. Tocar no nome abre o formulário. Ao guardar uma categoria, os ramos por cima dela abrem-se, para se ver onde ficou. O formulário de uma categoria tem o nome, a categoria de cima, os valores herdados (com a origem, como no produto) e as sugestões para os produtos novos. No modo Reordenar, as setas mudam a ordem entre irmãs.
  - **As raízes,** que são as secções da Lista e da Despensa, têm o ícone de uma pasta, a verde, e por baixo do nome o que têm: as subcategorias logo abaixo, as que a seta abre, e os produtos ativos do ramo inteiro ("5 subcategorias · 13 produtos", "1 produto", "Sem produtos"). Uma variedade não tem categoria, por isso cada família conta uma vez, como nos Produtos.
  - **As subcategorias** têm o nome a cinzento, com uma etiqueta verde antes, ligadas à de cima pela árvore das famílias, que desce do centro do ícone da raiz, ou da etiqueta de uma subcategoria aberta. Serve para qualquer número de níveis. O nome de uma subcategoria começa à direita do da raiz, e não só do ícone: com 48dp por nível a contar da margem, como as variedades, ficava à esquerda do nome da raiz, e parecia menos indentado.
  - **A etiqueta** ocupa a indentação, que sem nada antes do nome parecia exagerada, e diz o que a linha é: a raiz arruma, como uma pasta, e a subcategoria marca os produtos. É a etiqueta em seta, e não a de preço, que se confundiria com os preços dos lotes, e é verde, como o ícone das raízes, para não se confundir com o nome. Como nas imagens das famílias, a árvore para antes dela, sem lhe tocar. A primeira versão era um ponto, que mal se via.
  - **Todas as linhas têm a mesma altura,** com seta ou sem ela: o lugar da seta guarda também a altura (`ExpandSlot`).
  - **Porquê:** as raízes e as subcategorias tinham a mesma letra e só as separavam 24dp de indentação. Uma raiz sem subcategorias, sem a seta, ficava mais baixa e parecia filha da de cima. A primeira tentativa, as raízes a negrito com a árvore, não chegava: o que distingue uma raiz tem de ser a forma da linha, e não um pormenor da letra. A contagem diz o que está dentro antes de abrir o ramo ou de apagar a categoria.
- **As lojas** são uma lista simples de nomes, cada um com o ícone de uma loja à esquerda, verde como a pasta das raízes das categorias. Sem nenhuma, a lista diz para que servem: escolhê-las ao registar uma compra.
- **As categorias das receitas** são outra lista simples, com o ícone do livro de receitas à esquerda, nas cores do fundo de uma receita sem fotografia. Não têm número, como as raízes das categorias, que também dão as secções de um ecrã. A ordem delas é a das secções nas Receitas e no painel que escolhe a receita de uma refeição.
- **Os erros do servidor** aparecem em palavras, pelo código (`duplicate`, `dimension_locked`, `barcode_taken`…).
- **Tocar num produto** abre este formulário, como as outras linhas do catálogo abrem o delas. A ficha, com o stock, abre-se pela Despensa (com "Também sem stock" para os que não estão em casa), e o "Editar" da ficha abre o mesmo formulário. Um produto novo abre o formulário logo a seguir, para lhe juntar os códigos.

## Imagens

As imagens dos produtos, das embalagens e das receitas (docs/imagens.md). O Coil 3 descarrega-as com o cliente HTTP da conta (`Account.imageHttp`), que leva o token só nos pedidos para a casa onde se entrou; na web vai o cookie.
- **Onde se veem:** uma miniatura à esquerda na Despensa, no "Hoje", na Lista de compras, no catálogo e nas receitas, uma imagem pequena na ficha do produto (à esquerda do total), a imagem grande no topo da receita, e a da embalagem do lote no painel dele (a do código do lote ou, sem ele, a do produto). Sem imagem, a miniatura mostra a inicial do nome, para as linhas ficarem alinhadas; a ficha e o painel do lote também, para se ver onde a imagem vai ficar.
- **Ver em grande:** segurar a imagem mostra-a em grande, por cima de tudo e com o nome, e largar volta ao normal, como as fotografias de perfil do Instagram (`PeekableImage`). Só onde a imagem não é um botão: a ficha do produto, o painel do lote, a fotografia da receita e a imagem dos formulários. Nas listas e nos cartões das receitas, tocar abre o produto ou a receita, e segurar a miniatura disputava esse toque, por isso aí não abre. Um toque curto e o arrastar para rolar não abrem nada. Num leitor de ecrã, a imagem grande não acrescenta ao nome, por isso não tem uma ação própria.
- **A imagem de um produto** é a dele (a fruta) ou, sem ela, a da embalagem do código preferido, o último comprado (`House.shownImageId`). As listas calculam-nas todas de uma vez quando a casa muda (`ProductImages`), e não linha a linha. Na ficha, a embalagem lida tem precedência.
- **Sem rede:** no telemóvel ficam as que já se viram, na cache em disco do Coil. Como o mesmo id é sempre o mesmo ficheiro, a cache nunca fica desatualizada. Não se descarregam todas depois do pull, para não gastar dados nem espaço. Na web, guarda-as o browser, pelo `Cache-Control` do servidor.
- **Enviar:** no formulário do produto (a imagem do produto), no painel de cada código (a da embalagem) e no editor de receitas (a fotografia), só depois de criados. O recorte confirmado e a remoção gravam à parte do "Guardar".
- **De onde vem:** no Android, o seletor de fotografias do sistema, que não pede permissões, ou a câmara, que escreve num ficheiro da cache partilhado por um `FileProvider`. Como a app declara a permissão da câmara (para ler códigos), a câmara só abre com ela dada. Na web, um ficheiro; no telemóvel, o browser já oferece a câmara.
- **Recortar antes de enviar.** A app abre uma pré-visualização quadrada. Pode arrastar-se a imagem e ajustar o zoom. «Usar recorte» envia o quadrado visível em JPEG com qualidade 85. «Cancelar» mantém a imagem anterior. Para limitar a memória usada, a app reduz primeiro o lado maior a um máximo de 1600 px. O Android aplica a orientação da fotografia com o `ImageDecoder` (exceto no Android 8) e a web usa o `createImageBitmap`.

## Stock

A Despensa, a ficha do produto e o histórico (docs/fluxos.md, percursos 3 e 4).
- **As contas fazem-se no cliente** (`Pantry.kt`), com as regras do servidor: a ordem de uso, a embalagem de um lote e a do código preferido (ver [Stock](stock.md)). Assim, cada botão diz o que a operação vai fazer ("Gastar 600 ml"), e a Despensa e a ficha funcionam sem rede.
- **A Despensa** agrupa pela categoria raiz, como a Lista, e filtra por sítio (Despensa, Frigorífico, Congelador) e por uma categoria de qualquer nível, com tudo o que está por baixo. O filtro mostra os ramos com stock e mantém o ramo selecionado. Com «Também sem stock», entram todos os ramos com produtos ativos. A pesquisa procura nos nomes dos produtos e das categorias. As embalagens de cada linha contam-se em `House.packs`, e desenham-se em colunas alinhadas (`PackLines`), também na ficha e nos grupos de "Gastar" e "Abrir" (ver [Em embalagens](fluxos.md#regras-comuns)). Um pai aparece numa linha com o stock da família, que se abre nas variedades; os lotes do próprio pai (a batata da horta) são a última, "Variedade desconhecida", que abre a ficha do pai (ver [fluxos.md](fluxos.md#4-gastar-no-dia-a-dia)).
- **"Falta em casa"** (no "Hoje") conta a família no stock mínimo e no "manter sempre em casa" de um pai, como o servidor.
- **As operações** vão à API (`Stock`), e um pull traz os lotes como ficaram. Se o pull falhar, a operação já está feita, e o pull seguinte traz o resultado.
- **O que cada botão da ficha faz:**
  - gastar e deitar fora tiram o que o botão mostra de um lote, com o `lotId` dele, para o servidor não escolher outro. Os candidatos são os abertos, se houver, e senão todos, agrupados pelo produto, pela embalagem e pelo sítio (`House.consumeGroups`). Com um grupo só, é o primeiro lote dele pela ordem de uso; com mais, o painel dos grupos (`LotChoiceSheet`) pergunta. Num lote fechado sem código, em massa ou volume, `House.quickAmount` é null, e gastar pergunta quanto (`AmountSheet`, o mesmo de abrir, também no "Hoje"): sem quantidade, o servidor tirava o lote todo. Deitar fora tira uma embalagem, ou o lote solto inteiro;
  - abrir abre sempre o painel `OpenSheet`, com "Abri" e "Gastei", com os grupos dos fechados (`House.openGroups`) e a mesma regra. O que se abre é fixo (`House.opens`): uma unidade de abertura (`House.openingUnit`, a mesma do servidor) ou 1 un num lote que se corta em unidades (`House.cutsInUnits`, a cebola em un); num lote solto ao peso, diz-se quanto. `House.openInput` faz disso um `OpenInput`, com o que se gastou logo em `usedQty`, e por presença abre-se logo. Gastar uma parte de uma unidade manda a quantidade nessa unidade, e é o servidor que corta;
  - comprar compra uma embalagem, com o código dela: a do código lido, se se chegou à ficha a ler um código, ou a do único código do produto. Com mais códigos, o painel das embalagens (`PackSheet`) ordena-os do último comprado para o que nunca se comprou, pela mesma regra do código preferido (`House.packsToBuy`). Sem códigos, compra 1 unidade de visualização;
  - mudar de sítio escolhe entre os outros dois sítios e leva uma embalagem do primeiro lote que não está lá; num produto por presença, leva tudo;
  - acertar diz o que há fechado e aberto em cada linha (`AdjustRowsSheet`): cada código, com as fechadas em embalagens inteiras, e os lotes sem código, ou uma linha só num produto sem códigos ou contado à unidade. Só as linhas que mudaram vão, como partes de um pedido só (`AdjustInput.parts`), por isso desfazem-se juntas. Um lote acerta-se com `lotId`, e a receita acerta o total do produto;
  - "Gastar outra quantidade" aceita as unidades que convertem para o produto, e avisa se pedir mais do que há.
  - «Comprar outra quantidade» propõe o sítio que o perfil pede e um eventual lembrete. Mudar de sítio preserva o rótulo introduzido. A correção da data, a dispensa do lembrete e as instruções do rótulo estão na edição do lote. O que o lote pede para confirmar responde-se no painel ou no "Hoje", com "Sim, está bom".
- **Os lotes da ficha** agrupam-se pelo produto (numa família) e pela embalagem, em secções por sítio quando há mais do que um (`ProductUi.lotSections`, ver [fluxos.md](fluxos.md#3-ler-um-código)). Os títulos dos sítios são os títulos dos lotes. Sem lotes, não há título nenhum, só a nota "Não há em casa.": com um título "Lotes" só nesse caso, a ficha mudava de forma conforme havia stock ou não. O título do grupo é a embalagem, e por baixo ficam as embalagens (`PackLines`) e a variedade; a validade fica sempre à direita (ver [Os detalhes de uma linha](fluxos.md#regras-comuns)). Aberto, o grupo mostra os lotes, com a quantidade como título e, por baixo, a data de compra e a loja. O painel do lote mostra o lote todo, com a validade, a loja, a data de compra e o preço, também por kg, litro ou unidade ("1,99 € por 750 g (2,65 €/kg)"), menos quando a base já é 1 kg, 1 L ou 1 un ("0,89 € por 1 L"). Mostra só o que o lote tem: o que está vazio vê-se no "Editar", que tem sempre todos os campos.
- **O painel do lote:** tocar num lote da ficha abre-o. Tem as ações da ficha só sobre esse lote, com o `lotId` dele (gastar, abrir, deitar fora, mudar de sítio, acertar, no Congelador na unidade base), e "Editar", com a validade, a data de compra, a loja ou origem ("Horta da avó" é uma loja), a embalagem (os códigos do produto do lote, cada um com a marca e o conteúdo, e o fim do código quando dois ficariam iguais), o preço, a nota e, numa família, o produto. Chama-se embalagem, e não marca, porque a mesma marca tem vários códigos (a Super Bock mini e a de 33 cl). A edição grava com `PUT /stock/lots/{id}` e não tem "Desfazer" (ver [Editar um lote](stock.md#editar-um-lote)).
  - **A arrumação do painel:** primeiro o sítio e, se houver, o aviso numa caixa com o botão que o resolve ("Ainda está bom", "Mudar de sítio", "Dizer quando foi aberto" ou "Deitar fora"). Depois a **Conservação**, com o perfil, o rótulo, o que vale depois de aberto e de descongelado e os lembretes, cada um com o nome e o seu prazo ("Depois de descongelado: até 29 dez, 21:34 · 24 h"); o que conta agora leva a ampulheta e a cor do tom. Cada prazo diz-se uma vez só: no topo e na conservação ao mesmo tempo, o rótulo aparecia repetido. Depois o **Percurso**, com as datas por ordem, todas como "Comprado · 20 dez", e a loja e o preço na compra. Por fim as ações, em duas colunas: gastar e abrir em destaque, as outras em contorno, e "Deitar fora" no fim, a vermelho. Antes era uma lista só, com as datas fora de ordem e seis botões iguais, e o aviso pedia uma confirmação que só existia em "Editar".
  - **A loja** está sempre à vista, mesmo numa casa sem lojas. "Nova loja…" abre um campo para o nome, e a loja criada fica escolhida (ver [Criar onde se escolhe](fluxos.md#regras-comuns)). Antes, a escolha só aparecia com lojas, e numa casa nova parecia que o lote não tinha loja.
  - **O preço** é o da embalagem escolhida, como na Lista ("Preço da embalagem (1 L)"); sem embalagem, o do lote como está ("Preço do lote (600 g)"); por presença, como foi pago. Também se escreve por kg, litro ou unidade, como na Lista, e abre como foi guardado. Mudar de embalagem passa o preço para a nova. Se não se mexer no preço, ou se ficar escrito como se mostrava, vai como estava guardado, para não perder cêntimos a arredondar.
- **Famílias:** a família é uma ficha só, com o pai ("Todas") ou uma variedade escolhidos na lista do título (ver [fluxos.md](fluxos.md#3-ler-um-código)). O produto aberto é um estado do view model (`ProductViewModel.select`), que começa no produto da rota: escolher outro volta a montar a ficha para ele, sem navegar. Em "Todas", os botões seguem a ordem de uso da família, como no servidor; o código lido só conta no produto dele, ou em "Todas".
- **A última ação usada** aparece primeiro e em destaque. Fica só em memória: ao abrir a app outra vez, volta a ser "Gastar".
- **O aviso com "Desfazer" e o histórico** descrevem o batch a partir dos movimentos (`BatchDto.summary`): a operação, o produto, quanto mudou e, ao mudar de sítio, para onde. Mudar de sítio diz sempre "Mudaste 500 g de laranja para o Frigorífico", também ao congelar ou ao tirar do Congelador, com o ícone do botão "Mudar de sítio". "Descongelaste" não dizia para onde, e o lote ainda fica a descongelar. O que se tirou do Congelador diz-se na unidade base, como esses lotes se mostram. Um batch de quem está a usar a app diz "Gastaste…", e o de outra pessoa "Ana gastou…". Arrumar a lista, que mexe em vários produtos, diz só quantos.
- **O histórico** precisa de rede: mostra os últimos 50 batches, também os desfeitos, marcados como tal. As receitas não ficam no cliente, por isso o histórico pede-lhes o nome quando há alguma cozinhada.

## A app web

- **Servida pelo servidor:** o Ktor serve o build Wasm (`WEB_DIR`, ver o [README](../README.md#configuração-do-servidor)). Fica na mesma origem que a API, que é o que o cookie `SameSite=Strict` exige (ver [Cookie da sessão web](autenticacao.md#cookie-da-sessão-web)), e há uma só imagem para fazer deploy.
- **Caminhos:**
  - um ficheiro que existe é servido;
  - outro caminho recebe o `index.html`, para a navegação da app funcionar ao recarregar a página;
  - um caminho de `/api` ou `/sync` que não existe responde `404 route_not_found`, em JSON.
- **O histórico do browser:** a navegação está ligada ao histórico (`bindToNavigation`), por isso "Para trás" e "Para a frente" andam pelos ecrãs da app. O endereço diz só o ecrã (`#despensa`, `#produto`); recarregar a página volta ao "Hoje", porque a sessão é que conta e as receitas e o plano vêm da rede.
- **Barra lateral:** a partir de 840 dp de largura, em vez da barra em baixo (ver [Navegação](fluxos.md#navegação)).
- **Cache:** os `.wasm` têm um hash no nome e ficam em cache um ano. O `index.html` e o `client.js` mantêm o nome e são confirmados a cada visita, para ninguém ficar com uma versão antiga depois de um deploy.

## Bibliotecas

- **Compose Multiplatform 1.13,** com o Material3 da mesma versão. Na web, a 1.12 fixava a densidade ao carregar a página: com o zoom do browser ou a janela noutro monitor, o canvas ficava com a resolução antiga, e a app aparecia desfocada ou ampliada até se recarregar. A 1.13 volta a calcular a densidade quando o `devicePixelRatio` muda. O `ListItem` da 1.13 tem outras medidas (cantos arredondados, mais margem vertical, menos espaço à volta do texto); as linhas usam o `ListRow` (`client/…/ui/Parts.kt`), que o configura com as de antes, para o aspeto não mudar.
- **Navegação e estado:** o ViewModel e o Navigation da androidx, que já são multiplataforma. As rotas são objetos `@Serializable`.
- **Rede:** o cliente do Ktor, da mesma família do servidor, com o motor OkHttp no Android e o `fetch` do browser na web. Um só cliente configurado serve todos os pedidos, e na web leva o cookie.
- **Injeção de dependências:** o Koin. Cada plataforma junta um módulo com o cliente HTTP, o tipo de cliente (telemóvel ou web), onde fica a sessão e onde fica a casa (`client/…/di`).
- **Já decididas na [arquitetura](arquitetura.md#clientes):** Room KMP, Koin, Coil 3, CameraX com ML Kit, e o WorkManager para o push.
- **Strings:** nos resources do Compose, com pt-PT por omissão. Os códigos de erro da API (`code`) traduzem-se aqui.
- **Tema:** um esquema fixo a partir do verde-azeitona do protótipo. Não usa as cores dinâmicas do Android 12, para a app ser igual em todos os telemóveis e na web.
- **Língua:** a app é só em pt-PT, e o Material também: o calendário, o relógio e os nomes dos meses seguiam a língua do browser ou do telemóvel, e apareciam em inglês ("Selected date", "Hour"). Na web, o `main` fixa `navigator.languages` em pt-PT antes de o Compose a ler; no Android, a `MainActivity` usa uma configuração em pt-PT. As strings da app estão só em `values`, por isso não mudam. A semana do calendário começa à segunda, como no Plano e nas rotações: o CLDR, que o browser e o Android seguem, põe Portugal ao domingo. No Android pede-se `pt-PT-u-fw-mon`; na web, onde o Compose só guarda a língua e a região, o `main` fixa também o `Intl.Locale.weekInfo`.
- **Leitor de ecrã:** o que a cor ou um ícone dizem também chega a quem não vê. A ampulheta de uma etiqueta descreve o tom ("passou o prazo, 21 dez"), o ícone do sítio diz qual é ("Congelador"), o `Expander` anuncia se está aberto ou fechado, e os títulos dos grupos ("Pede atenção", "Passou o prazo", os grupos do painel de perfis) estão marcados como títulos, para se saltar entre eles. As cores passam o contraste da WCAG AA nos dois temas (as etiquetas ficam à volta de 7:1).
- **Foco do teclado:** o anel do Material (dois traços, `secondary` por fora e `onSecondary` por dentro, `RippleDefaults.InsetFocusRingThemeConfiguration` no tema), em vez do realce de 10%, que mal se via no tema escuro. Só se vê depois de usar o teclado, como o `:focus-visible` dos browsers (`focusVisible`): na web, um clique também foca o botão, e o anel ficava em tudo o que se clicou. Depois de um clique, o anel fica transparente; trocar para o realce não chegava a tempo do primeiro Tab. O anel desenha-se por dentro, por isso um clique numa forma arredondada usa `shapedClickable`, que lhe dá a forma (os botões e os chips do Material já a dão), e um alvo não cola ao texto: em Hoje, a miniatura e o nome eram duas paragens do Tab para a ficha, e o anel tapava a primeira letra, por isso passaram a um só alvo, com a margem por dentro.

## Segurança no Android

- **A sessão** (com o token) fica no DataStore, cifrada com o Tink e uma chave do Android Keystore (`DataStoreSessionStorage`). O [EncryptedSharedPreferences foi descontinuado](https://developer.android.com/jetpack/androidx/releases/security), e o `datastore-tink` ainda não é estável, por isso a cifra faz-se à mão com o Tink. Se o Keystore for limpo, a sessão deixa de se ler e entra-se outra vez.
- **Sem cópias de segurança:** `allowBackup="false"` até ao Android 11, e regras de extração de dados que excluem tudo a partir do 12. O token não sai do telemóvel; o resto descarrega-se outra vez.
- **HTTPS obrigatório** nas versões normais da app (ver [fluxos.md](fluxos.md#7-primeira-utilização)).

## Definições da casa

`GET` e `PUT /api/v1/settings`, com um objeto tipado (`{"dueSoonDays": 5}`). O código está em `server/src/main/kotlin/…/settings/`.
- **Guardadas por chave:** cada definição é uma linha de `app_setting` (`due_soon_days`, com o número em `jsonb`). Uma chave que ainda não foi gravada tem o valor por omissão.
- **Lê-se e grava-se o objeto inteiro,** como os produtos. São da casa, e qualquer pessoa as muda.
- **Os dias de aviso** vão de 1 a 30, com 5 por omissão (`400 invalid_value` fora disso). Com 0, o "A acabar o prazo" ficava sempre vazio.
- **Vão inteiras em cada pull** (ver [Pull](lista-de-compras.md#pull)), porque são poucas e o "Hoje" precisa delas sem rede. Não têm versão, por isso não dependem do cursor. No telemóvel, ficam guardadas como mais uma linha do `RowStore`.
- **No ecrã das Definições,** os dias mudam-se com − e +, e só com rede. Vários toques seguidos gravam uma só vez.

## Pessoas e password

Nas Definições, com as rotas de [utilizadores](autenticacao.md#rotas) (`People`). Não ficam no cliente, por isso precisam de rede (docs/fluxos.md, percurso 7).
- **As pessoas da casa** aparecem pelo nome, com as desativadas no fim e "tu" em quem entrou.
- **Acrescentar pessoa** pede o nome, o nome de utilizador e a password inicial, que se vê, porque é para a dar à pessoa. Um erro do servidor (nome de utilizador repetido, password curta) fica no formulário, para se corrigir sem escrever tudo outra vez.
- **Tocar noutra pessoa** desativa ou reativa a conta, depois de confirmar: desativar termina as sessões dela em todos os dispositivos, e reativar não as devolve. Ninguém se desativa a si próprio.
- **Mudar a password** pede a atual e a nova. As sessões nos outros dispositivos terminam; esta continua.
- **Os dispositivos** (`Devices`, com [`GET /auth/tokens`](autenticacao.md#rotas)) são onde a conta de quem entrou está aberta: este primeiro, com "este", e os outros do usado há menos tempo para o usado há mais. Uma sessão web aparece como o browser e o sistema ("Firefox em Linux"), que a app tira do User-Agent guardado como nome; um User-Agent que não reconhece aparece como veio.
- **Tocar noutro dispositivo** termina a sessão lá, depois de confirmar: quem lá estiver volta à entrada, e o que estiver guardado nesse dispositivo não se apaga. A sessão deste termina-se com "Terminar sessão".

## Testes

- **Lógica:** os cálculos (o "Hoje", as contas do stock, o que falta de uma receita) testam-se em `commonTest`, com dados falsos.
- **Sincronização:** o `client-data` corre também na JVM, com o SQLite incluído no Room. Os testes do servidor (`ClientTest`) usam-no contra o servidor verdadeiro e o PostgreSQL dos testes, dentro do `./gradlew build`, como o usa a app: a primeira utilização, a entrada, os pulls, o token revogado, preparar a casa, o cookie da web, as definições, as operações de stock, o plano e as rotações, "Atualizar com o que falta", os códigos desconhecidos (com um Open Food Facts falso), cozinhar e escrever uma receita, os produtos no plano, as pessoas e a password, as imagens, e o catálogo. Não precisa de emulador.
- **Guardar:** o `RoomRowStore` testa-se na JVM com um ficheiro a sério, e a `HouseStore` em `commonTest`, também no Node.js.
- **Ecrãs:** sem testes de interface por agora.
- **Wasm:** os testes do `shared` correm também no Node.js, além da JVM.

## Ambiente

O flake traz o Android SDK (plataforma 37.1, build-tools 36.0.0 e o `adb`), o Node.js e o Binaryen. A licença do Android SDK foi aceite pelo dono do projeto (`android_sdk.accept_license`).

- **Versões do SDK:**
  - o `compileSdk` é 37.1 (o `minorApiLevel` é 1), porque as bibliotecas do Compose 1.13 o exigem;
  - as build-tools são as 36.0.0, as que o AGP 9.5 usa por omissão, porque o SDK do Nix é só de leitura e o AGP não consegue instalar outras;
  - o `minSdk` é 26 (Android 8).
- **O que o NixOS obrigou a mudar:**
  - **aapt2:** o que o AGP descarrega do Maven não corre; o flake aponta `android.aapt2FromMavenOverride` para o do SDK;
  - **Node.js e wasm-opt:** o Kotlin/Wasm não os descarrega (`download = false` no `build.gradle.kts` da raiz) e usa os do flake;
  - **npm em vez de Yarn:** `kotlin.js.yarn=false`, para usar o npm que vem com o Node.js.
- **JAXB:** o plugin do jOOQ só se declara no módulo do servidor. Traz o JAXB novo, e o AGP precisa do antigo para ler o SDK; no mesmo classpath, ganhava o novo.
- **Memória:** o daemon do Gradle tem 4 GB (`org.gradle.jvmargs`), porque o AGP, o Compose e o Kotlin/Wasm não cabem nos 512 MB por omissão.
- **No telemóvel:** com a depuração USB ligada nas opções de programador, `./gradlew :androidApp:installDebug` instala a app pelo `adb`.
- **Uma release no telemóvel:** o APK da página da release (ver o [README](../README.md#releases)) instala-se por cima da release anterior. Não se instala por cima da versão de desenvolvimento, nem o contrário, porque esta é assinada com a chave de debug. Para trocar, sincroniza-se até a outbox ficar vazia e desinstala-se; a casa volta no pull. A release só fala HTTPS.
- **O servidor local no telemóvel:** `adb reverse tcp:8080 tcp:8080` leva o `localhost:8080` do telemóvel ao computador, pelo cabo. Na app, o servidor é `http://localhost:8080`; só a versão de desenvolvimento aceita HTTP (`usesCleartextTraffic` no manifesto de debug).
- **Uma app de teste ao lado:** `./gradlew :androidApp:installDebug -PsideBySide` instala a versão de desenvolvimento com outro id (`io.github.leand12.grocy.dev`) e outro nome ("Grocy dev"), ao lado da app da casa. Serve para testar com o servidor local e uma base de teste sem tocar na casa nem na outbox da app instalada, que mudar de servidor obrigava a trocar. Tira-se com `adb uninstall io.github.leand12.grocy.dev`.
- **Outra base de desenvolvimento:** `./gradlew :server:run -PdevDatabase=casa_nova` usa outra base em vez da `dev`, por exemplo para experimentar uma casa nova sem perder a outra.
