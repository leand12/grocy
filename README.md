# grocy

Gestão de cozinha (despensa, receitas, plano de refeições, lista de compras), inspirada no
[Grocy](https://github.com/grocy/grocy) mas feita de raiz. A arquitetura está em
[docs/arquitetura.md](docs/arquitetura.md), o modelo de dados em
[docs/modelo-de-dados.md](docs/modelo-de-dados.md), a autenticação em
[docs/autenticacao.md](docs/autenticacao.md), a API do catálogo em [docs/catalogo.md](docs/catalogo.md), a do stock em [docs/stock.md](docs/stock.md), a lista de compras com a sincronização em [docs/lista-de-compras.md](docs/lista-de-compras.md), as receitas em [docs/receitas.md](docs/receitas.md), o plano de refeições em [docs/plano.md](docs/plano.md), as imagens em [docs/imagens.md](docs/imagens.md), o Open Food Facts em [docs/open-food-facts.md](docs/open-food-facts.md) e os percursos dos clientes em [docs/fluxos.md](docs/fluxos.md).

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `shared/` | Código partilhado com os clientes (Kotlin Multiplatform): quantidades, preços, conversão de unidades e o relógio da sincronização |
| `server/` | Servidor Ktor (JVM 25), PostgreSQL 18 com Flyway e jOOQ |
| `buildSrc/` | PostgreSQL local usado pelo build (código jOOQ, testes e `run`) |
| `docs/` | Documentação de desenho |

## Desenvolvimento

É preciso um JDK 25 e os binários do PostgreSQL 18 (`initdb`, `pg_ctl`) no PATH. Com Nix:

```bash
nix develop
```

Dentro dessa shell:

```bash
./gradlew build             # gera o código jOOQ, compila e corre os testes do shared e do server
./gradlew :server:run       # servidor em http://localhost:8080 (Ctrl+C para parar)
```

- O build arranca sozinho um PostgreSQL em `127.0.0.1:55433`, com os dados em `server/build/postgres/`, e pára-o no fim. Não é preciso Docker.
- O código jOOQ é gerado a partir das migrações em `server/src/main/resources/db/migration`, e só é gerado de novo quando elas mudam.
- O `run` usa a base `dev`, que se mantém até um `./gradlew clean`.

## Configuração do servidor

| Variável | Por omissão | Notas |
|---|---|---|
| `DATABASE_JDBC_URL` | obrigatória | No Kubernetes, a chave `jdbc-uri` do secret do CloudNativePG |
| `DATABASE_USER`, `DATABASE_PASSWORD` | vazias | Só se não vierem no URL |
| `PORT` | `8080` | |
| `TRUST_PROXY_HEADERS` | `false` | `true` atrás do ingress, para o HTTPS e o IP do cliente virem dos cabeçalhos `X-Forwarded-*`. Nunca com o servidor exposto diretamente. |
| `TIME_ZONE` | `Europe/Lisbon` | O fuso da casa: decide o que é "hoje" nas validades e nas datas de compra e de abertura |
| `IMAGES_DIR` | `images` | A pasta das imagens; no Kubernetes, um volume, que tem de entrar nos backups. O `run` do Gradle usa `server/build/images` |
| `OPEN_FOOD_FACTS_ENABLED` | `true` | `false` desliga as sugestões do Open Food Facts, que enviam para fora os códigos lidos. Ligado, o servidor precisa de acesso à internet |
| `OPEN_FOOD_FACTS_URL` | `https://world.openfoodfacts.org` | O endereço da API (por exemplo, o de testes do Open Food Facts) |

As migrações são aplicadas no arranque.

## Primeiro arranque

Enquanto não houver utilizadores, o servidor escreve no log um código de configuração:

```
Ainda não há utilizadores. Código para criar o primeiro: JJDY-BKNK-55RA-J221
```

Com esse código cria-se o primeiro utilizador; os outros são criados por ele. Por exemplo, com `curl`:

```bash
curl -X POST http://localhost:8080/api/v1/setup -H 'Content-Type: application/json' -d '{"code": "JJDY-BKNK-55RA-J221", "username": "leandro", "displayName": "Leandro", "password": "…"}'
```

Os detalhes estão em [docs/autenticacao.md](docs/autenticacao.md).
