# grocy

Gestão de cozinha (despensa, receitas, plano de refeições, lista de compras), inspirada no
[Grocy](https://github.com/grocy/grocy) mas feita de raiz. A arquitetura está em
[docs/arquitetura.md](docs/arquitetura.md), o modelo de dados em
[docs/modelo-de-dados.md](docs/modelo-de-dados.md), a autenticação em
[docs/autenticacao.md](docs/autenticacao.md), a API do catálogo em [docs/catalogo.md](docs/catalogo.md), a do stock em [docs/stock.md](docs/stock.md), a lista de compras com a sincronização em [docs/lista-de-compras.md](docs/lista-de-compras.md), as receitas em [docs/receitas.md](docs/receitas.md), o plano de refeições em [docs/plano.md](docs/plano.md), as imagens em [docs/imagens.md](docs/imagens.md), o Open Food Facts em [docs/open-food-facts.md](docs/open-food-facts.md), os percursos dos clientes em [docs/fluxos.md](docs/fluxos.md) e a forma dos clientes em [docs/clientes.md](docs/clientes.md).

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `shared/` | Código partilhado entre o servidor e os clientes (Kotlin Multiplatform): o formato do JSON da API, quantidades, preços, conversão de unidades e o relógio da sincronização |
| `server/` | Servidor Ktor (JVM 25), PostgreSQL 18 com Flyway e jOOQ |
| `client/` | A app (Compose Multiplatform), igual no Android e na web |
| `androidApp/` | O arranque da app no Android |
| `buildSrc/` | PostgreSQL local usado pelo build (código jOOQ, testes e `run`) |
| `docs/` | Documentação de desenho |

## Desenvolvimento

É preciso um JDK 25, os binários do PostgreSQL 18 (`initdb`, `pg_ctl`), o Node.js, o `wasm-opt` (Binaryen) e o Android SDK. O flake traz tudo:

```bash
nix develop
```

Com o [direnv](https://direnv.net/) (e o nix-direnv), o `.envrc` carrega o mesmo ambiente ao entrar na pasta, depois de um `direnv allow`.

Dentro dessa shell:

```bash
./gradlew build                              # tudo: código jOOQ, testes, a app Android e a app web
./gradlew :server:run                        # servidor em http://localhost:8080 (Ctrl+C para parar)
./gradlew :client:wasmJsBrowserDistribution  # build da app web, que o run serve em http://localhost:8080
./gradlew :androidApp:installDebug           # instala a app no telemóvel ligado pelo adb
```

- O build arranca sozinho um PostgreSQL em `127.0.0.1:55433`, com os dados em `server/build/postgres/`, e pára-o no fim. Não é preciso Docker.
- O código jOOQ é gerado a partir das migrações em `server/src/main/resources/db/migration`, e só é gerado de novo quando elas mudam.
- O `run` usa a base `dev`, que se mantém até um `./gradlew clean`.
- Para instalar no telemóvel, liga a depuração USB nas opções de programador e confirma com `adb devices` que ele aparece.
- Com `adb reverse tcp:8080 tcp:8080`, o telemóvel chega ao servidor local em `http://localhost:8080` (só a versão de desenvolvimento da app aceita HTTP).
- `./gradlew :server:run -PdevDatabase=outra` usa outra base em vez da `dev`, por exemplo para experimentar uma casa nova.
- O ambiente Android tem algumas adaptações ao NixOS, descritas em [docs/clientes.md](docs/clientes.md#ambiente).

## Configuração do servidor

| Variável | Por omissão | Notas |
|---|---|---|
| `DATABASE_JDBC_URL` | obrigatória | No Kubernetes, a chave `jdbc-uri` do secret do CloudNativePG |
| `DATABASE_USER`, `DATABASE_PASSWORD` | vazias | Só se não vierem no URL |
| `PORT` | `8080` | |
| `TRUST_PROXY_HEADERS` | `false` | `true` atrás do ingress, para o HTTPS e o IP do cliente virem dos cabeçalhos `X-Forwarded-*`. Nunca com o servidor exposto diretamente. |
| `TIME_ZONE` | `Europe/Lisbon` | O fuso da casa: decide o que é "hoje" nas validades e nas datas de compra e de abertura |
| `IMAGES_DIR` | `images` | A pasta das imagens; no Kubernetes, um volume (na imagem, `/data/images`). O `run` do Gradle usa `server/build/images/<base>`, uma pasta por base, porque a limpeza apaga os ficheiros que a sua base não conhece |
| `OPEN_FOOD_FACTS_ENABLED` | `true` | `false` desliga as sugestões do Open Food Facts, que enviam para fora os códigos lidos. Ligado, o servidor precisa de acesso à internet |
| `OPEN_FOOD_FACTS_URL` | `https://world.openfoodfacts.org` | O endereço da API (por exemplo, o de testes do Open Food Facts) |
| `WEB_DIR` | vazia | A pasta da app web (o build Wasm do módulo `client`; na imagem, `/app/web`). Vazia, o servidor só serve a API. O `run` do Gradle usa `client/build/dist/wasmJs/productionExecutable` |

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

## Releases

Uma versão é um ramo `release/X.Y`, e cada push nele faz a release `vX.Y.Z`, com o APK assinado e a imagem. As regras estão em [docs/arquitetura.md](docs/arquitetura.md#infraestrutura).

- **Versão nova:** a partir do `main`. O primeiro push faz a `vX.Y.0`.

  ```bash
  git switch -c release/0.2 origin/main
  git push -u origin release/0.2
  ```

- **Correção:** depois do merge no `main`, os commits do PR passam para o ramo, e o push faz o patch seguinte.

  ```bash
  git switch release/0.2
  git cherry-pick -x <commits do PR>
  git push
  ```

O APK fica na página da release, no GitHub, e instala-se por cima da release anterior (ver [Ambiente](docs/clientes.md#ambiente)).

**A keystore**, uma vez, fora do repositório:

```bash
keytool -genkeypair -keystore grocy-release.jks -alias grocy -keyalg RSA -keysize 4096 -validity 10000
```

Vai para os secrets do GitHub (Settings → Secrets and variables → Actions):

| Secret | Valor |
|---|---|
| `ANDROID_KEYSTORE` | a keystore em base64 (`base64 -w0 grocy-release.jks`) |
| `ANDROID_KEYSTORE_PASSWORD` | a password da keystore |
| `ANDROID_KEY_ALIAS` | `grocy` |
| `ANDROID_KEY_PASSWORD` | a password da chave; numa keystore PKCS12, a de omissão do `keytool`, é a mesma da keystore |

A keystore guarda-se com cópia: sem ela, a app instalada deixa de se atualizar.

## Deploy

A app corre no `atlas` (k3s), em `https://grocy.ruojide.dev`. Os manifestos estão no repositório `leand12/ruojide`, em `apps/grocy`, e o Flux aplica-os. As decisões estão em [docs/arquitetura.md](docs/arquitetura.md#infraestrutura).

Uma release chega sozinha ao cluster:

1. **O workflow da release** (`.github/workflows/release.yml`) corre o build e envia a imagem `ghcr.io/leand12/grocy:X.Y.Z`. Os PRs e o `main` só correm o build (`ci.yml`).
2. **O Flux**, no `ruojide`, vê a versão nova em menos de 5 minutos e, se for a mais alta, escreve-a em `apps/grocy/deployment.yaml` e faz commit no `main` do `ruojide`. Depois aplica-a como qualquer outro push; as migrações correm no arranque.
3. **Da primeira vez,** o código de configuração aparece no log:

   ```bash
   kubectl logs -n grocy deploy/grocy | grep Código
   ```

Para ver em que ponto está o deploy, há o `flux get images all -n grocy`. Para montar a imagem localmente, sem a enviar, há o `./gradlew :server:jibBuildTar`.

**Acesso de fora de casa:** o `atlas` e o telemóvel estão no mesmo tailnet do Tailscale, e o DNS de `grocy.ruojide.dev` aponta para o IP do `atlas` no tailnet (`tailscale ip -4`, no `atlas`).

## Licença

[MIT](LICENSE).
