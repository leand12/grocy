# CLAUDE.md

Gestão de cozinha inspirada no Grocy, feita de raiz. As decisões estão em `docs/`:
- [docs/arquitetura.md](docs/arquitetura.md): âmbito, stack, infraestrutura e decisões em aberto;
- [docs/modelo-de-dados.md](docs/modelo-de-dados.md): esquema, regras de negócio e sincronização;
- [docs/autenticacao.md](docs/autenticacao.md): primeiro utilizador, passwords, tokens, cookie e rotas de acesso;
- [docs/catalogo.md](docs/catalogo.md): rotas e regras de produtos, códigos de barras, unidades e conversões;
- [docs/stock.md](docs/stock.md): rotas e regras dos lotes, das operações de stock, de desfazer e de aplicar a lista;
- [docs/lista-de-compras.md](docs/lista-de-compras.md): listas e itens, regras de conflito, push e pull da sincronização, o cálculo do que falta e as limpezas periódicas;
- [docs/receitas.md](docs/receitas.md): receitas e ingredientes, disponibilidade no stock e cozinhar;
- [docs/plano.md](docs/plano.md): refeições do dia, rotações, alterações pontuais e o plano de uma data;
- [docs/imagens.md](docs/imagens.md): envio e leitura das imagens, onde ficam os ficheiros e a limpeza;
- [docs/open-food-facts.md](docs/open-food-facts.md): sugestões e imagens do Open Food Facts para códigos desconhecidos;
- [docs/fluxos.md](docs/fluxos.md): os percursos dos clientes, a navegação e as decisões de cada percurso;
- [docs/clientes.md](docs/clientes.md): os módulos dos clientes, os dados, a app web servida pelo servidor e o ambiente Android no NixOS.

A estrutura do repositório e a configuração do servidor estão no [README](README.md).

## Comandos

O shell do Claude já tem o ambiente do flake: um hook `SessionStart` (`.claude/settings.json`) corre o `direnv export` do `.envrc` no início de cada sessão. Por isso os comandos correm diretamente:

```bash
./gradlew build                                 # tudo: gera o jOOQ, compila, corre os testes e faz a app Android e a web
./gradlew :server:test --tests '*SchemaTest*'   # só uma classe de testes do servidor
./gradlew :shared:jvmTest                       # só os testes do módulo shared
./gradlew :client:wasmJsBrowserDistribution     # a app web, que o :server:run serve
./gradlew :androidApp:installDebug              # instala a app no telemóvel ligado pelo adb
```

- **Sem o ambiente:** se o `java` não estiver no PATH (o hook falhou, ou o `.envrc` ainda não foi autorizado com `direnv allow`), prefixa-se com `nix develop -c`. O mesmo se o `flake.nix` mudar a meio da sessão: o ambiente só se atualiza na sessão seguinte.
- **Servidores do `preview_start`:** as entradas do `.claude/launch.json` não passam pelo hook e continuam com `nix develop -c`.
- **PostgreSQL:** o build arranca-o sozinho em `127.0.0.1:55433`, com os binários do PATH. Não há Docker.
- **Ficheiros novos:** um flake num repositório git só vê os ficheiros que o git conhece. Se o `flake.nix` ou o `flake.lock` ainda não estiverem no git, usa-se `nix develop path:$PWD -c …`.
- **`:server:run`** fica a correr até Ctrl+C, por isso corre em segundo plano.

## Convenções

- **Língua:** docs, comentários, mensagens de erro e nomes de testes em pt-PT. Os identificadores (Kotlin, tabelas e colunas SQL) ficam em inglês.
- **Commits:** em inglês, no formato [Conventional Commits](https://www.conventionalcommits.org): `tipo(âmbito opcional): descrição`, com o tipo `feat`, `fix`, `docs`, `refactor`, `test`, `build` ou `chore` (por exemplo, `feat(client): look up new barcodes in Open Food Facts`). Os nomes das branches também ficam em inglês, em kebab-case.
- **Base de dados:**
  - a integridade é garantida por FKs, CHECKs e restrições;
  - os triggers são só para metadados de sincronização, e não há lógica de negócio em triggers nem em vistas;
  - as regras do esquema estão testadas em `SchemaTest`, e uma regra nova leva um teste.
- **Números:** nunca vírgula flutuante.
  - Quantidades em unidade base, em `numeric(14,3)`;
  - preços em euros, em `numeric(10,2)`;
  - no JSON vão como texto decimal.
- **jOOQ:** o código é gerado a partir das migrações para `io.github.leand12.grocy.db`. Não se edita à mão. As colunas `NOT NULL` com valor por omissão aparecem como anuláveis.
- **JDBC:** bloqueia, por isso as consultas correm dentro de `db.io { }`.
- **Quantidades e preços no código:** `Quantity`, `Factor` e `Money` do módulo `shared`, e não `BigDecimal` nem `Double`. A conversão para `numeric` está em `catalog/Conversions.kt`.
- **Testes:** `TestDatabase.fresh()` dá a cada teste uma base nova, já migrada. `rejects(sqlState, sql)` confirma que uma restrição falha.
- **Room:** mudar as tabelas do telemóvel sobe `HouseDatabase.VERSION`, leva uma migração e junta o esquema novo de `client-data/schemas` ao commit. Nunca se apaga a base, por causa da outbox (ver [Como a casa fica guardada](docs/clientes.md#como-a-casa-fica-guardada)).
- **Cliente:** as strings dos ecrãs ficam nos resources do Compose (`client/src/commonMain/composeResources`), e nunca no código. Os DTOs da API estão no `shared`, e o servidor só os constrói (`*Mapping.kt`).

## Forma de trabalhar

- **Decisões de desenho:** discutem-se primeiro. Os docs e as migrações só se escrevem depois de estarem alinhadas.
- **Onde ficam:** uma decisão tomada vai para `docs/`, com o porquê e as regras (as colunas estão nas migrações). Se o esquema mudar, atualiza-se `docs/modelo-de-dados.md`.
- **Referências:** o Grocy (MIT) e o Grocy Android (GPL-3.0) servem de referência. Do Android só se aproveitam ideias, não código.
