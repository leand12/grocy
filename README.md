# grocy

Gestão de cozinha (despensa, receitas, plano de refeições, lista de compras), inspirada no
[Grocy](https://github.com/grocy/grocy) mas feita de raiz. A arquitetura está em
[docs/arquitetura.md](docs/arquitetura.md) e o modelo de dados em
[docs/modelo-de-dados.md](docs/modelo-de-dados.md).

## Estrutura

| Pasta | Conteúdo |
|---|---|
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
./gradlew :server:build     # gera o código jOOQ, compila e corre os testes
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

As migrações são aplicadas no arranque.
