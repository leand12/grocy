# Clientes

A app Android e a app web são o mesmo código, em Compose Multiplatform com Material 3. Os percursos, a navegação e o que cada ecrã faz estão em [fluxos.md](fluxos.md). Este documento descreve a forma do código, os dados e o ambiente.

## Módulos

| Módulo | O que tem | Alvos |
|---|---|---|
| `shared` | O formato do JSON da API, as quantidades, os preços, a conversão de unidades e o relógio da sincronização | JVM, Android e Wasm |
| `client` | A app: ecrãs, ViewModels e dados | Android e Wasm |
| `androidApp` | Só o arranque no Android: a Activity, o manifesto e o ícone | Android |

- **Dois módulos para o Android:** o [AGP 9](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html) já não aceita o plugin do Kotlin Multiplatform e o da aplicação Android no mesmo módulo. O `client` usa o plugin de biblioteca KMP (`com.android.kotlin.multiplatform.library`), e o `androidApp` empacota-o.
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

## A app web

- **Servida pelo servidor:** o Ktor serve o build Wasm (`WEB_DIR`, ver o [README](../README.md#configuração-do-servidor)). Fica na mesma origem que a API, que é o que o cookie `SameSite=Strict` exige (ver [Cookie da sessão web](autenticacao.md#cookie-da-sessão-web)), e há uma só imagem para fazer deploy.
- **Caminhos:**
  - um ficheiro que existe é servido;
  - outro caminho recebe o `index.html`, para a navegação da app funcionar ao recarregar a página;
  - um caminho de `/api` ou `/sync` que não existe responde `404 route_not_found`, em JSON.
- **Cache:** os `.wasm` têm um hash no nome e ficam em cache um ano. O `index.html` e o `client.js` mantêm o nome e são confirmados a cada visita, para ninguém ficar com uma versão antiga depois de um deploy.

## Bibliotecas

- **Compose Multiplatform 1.12,** com o Material3 que a JetBrains publica para ele (`1.12.0-alpha03`, a única versão para o 1.12).
- **Navegação e estado:** o ViewModel e o Navigation da androidx, que já são multiplataforma. As rotas são objetos `@Serializable`.
- **Rede:** o cliente do Ktor, da mesma família do servidor.
- **Já decididas na [arquitetura](arquitetura.md#clientes):** Room KMP, Koin, Coil 3, CameraX com ML Kit, e o WorkManager para o push.
- **Strings:** nos resources do Compose, com pt-PT por omissão. Os códigos de erro da API (`code`) traduzem-se aqui.
- **Tema:** um esquema fixo a partir do verde-azeitona do protótipo. Não usa as cores dinâmicas do Android 12, para a app ser igual em todos os telemóveis e na web.

## Segurança no Android

- **O token** fica no DataStore, cifrado com o Tink e uma chave do Android Keystore. O [EncryptedSharedPreferences foi descontinuado](https://developer.android.com/jetpack/androidx/releases/security).
- **Sem cópias de segurança:** `allowBackup="false"` até ao Android 11, e regras de extração de dados que excluem tudo a partir do 12. O token não sai do telemóvel; o resto descarrega-se outra vez.
- **HTTPS obrigatório** nas versões normais da app (ver [fluxos.md](fluxos.md#7-primeira-utilização)).

## Definições da casa

`GET` e `PUT /api/v1/settings`, com um objeto tipado (`{"dueSoonDays": 5}`) guardado na tabela `app_setting`. As definições vão inteiras em cada pull, porque são poucas e o "Hoje" precisa delas sem rede. Ainda não estão feitas; entram com o "Hoje".

## Testes

- **Lógica:** os ViewModels e os cálculos (o "Hoje", a disponibilidade) testam-se em `commonTest`, com dados falsos.
- **Sincronização:** o motor (Room, outbox, push e pull) corre também na JVM, com o SQLite incluído no Room, contra o servidor verdadeiro e o PostgreSQL dos testes, dentro do `./gradlew build`. Não precisa de emulador.
- **Ecrãs:** sem testes de interface por agora.
- **Wasm:** os testes do `shared` correm também no Node.js, além da JVM.

## Ambiente

O flake traz o Android SDK (plataforma 37.0, build-tools 36.0.0 e o `adb`), o Node.js e o Binaryen. A licença do Android SDK foi aceite pelo dono do projeto (`android_sdk.accept_license`).

- **Versões do SDK:**
  - o `compileSdk` é 37, porque as bibliotecas do Compose 1.12 o exigem;
  - as build-tools são as 36.0.0, as que o AGP 9.5 usa por omissão, porque o SDK do Nix é só de leitura e o AGP não consegue instalar outras;
  - o `minSdk` é 26 (Android 8).
- **O que o NixOS obrigou a mudar:**
  - **aapt2:** o que o AGP descarrega do Maven não corre; o flake aponta `android.aapt2FromMavenOverride` para o do SDK;
  - **Node.js e wasm-opt:** o Kotlin/Wasm não os descarrega (`download = false` no `build.gradle.kts` da raiz) e usa os do flake;
  - **npm em vez de Yarn:** `kotlin.js.yarn=false`, para usar o npm que vem com o Node.js.
- **JAXB:** o plugin do jOOQ só se declara no módulo do servidor. Traz o JAXB novo, e o AGP precisa do antigo para ler o SDK; no mesmo classpath, ganhava o novo.
- **Memória:** o daemon do Gradle tem 4 GB (`org.gradle.jvmargs`), porque o AGP, o Compose e o Kotlin/Wasm não cabem nos 512 MB por omissão.
- **No telemóvel:** com a depuração USB ligada nas opções de programador, `./gradlew :androidApp:installDebug` instala a app pelo `adb`.
