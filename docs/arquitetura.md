# Arquitetura

Gestão de cozinha (despensa, receitas, plano de refeições e lista de compras) para 3–4 casas.
É inspirada no [Grocy](https://github.com/grocy/grocy) v4.7.1, mas feita de raiz: não é um fork, não acompanha o Grocy e não importa dados dele.

Este documento descreve a forma geral do sistema e as decisões em aberto. O esquema, as regras de stock, a lista de compras, a sincronização e o que fica fora da v1 estão em [modelo-de-dados.md](modelo-de-dados.md).

## Porquê de raiz

O Grocy guarda tudo em SQLite sem FKs e põe a lógica em vistas e triggers. Isso deixa linhas órfãs, e os decimais acabam guardados em vírgula flutuante.
Aqui é a base de dados que garante a integridade, e a lógica fica no serviço Kotlin. A comparação ponto a ponto está em [Comparação com o Grocy](modelo-de-dados.md#comparação-com-o-grocy).

## Âmbito

- **Módulos:** despensa, receitas, plano de refeições e lista de compras. Os outros módulos do Grocy (tarefas domésticas, baterias, equipamentos…) ficam de fora.
- **Línguas:** i18n desde o início, com pt-PT por omissão.
- **Moeda:** euros.

## Casas e utilizadores

- **Uma instância por casa:** cada casa tem o seu pod da aplicação e a sua `Cluster` do CloudNativePG. O código é single-tenant e não tem `household_id`.
- **Contas próprias:** uma por pessoa e por casa. Todos os utilizadores de uma casa têm as mesmas permissões. O login externo (OIDC) pode entrar mais tarde sem mexer em `app_user`.
- **Uma pessoa em duas casas:** tem uma conta em cada uma; nunca há uma conta com duas casas. As casas podem estar em servidores com endereços diferentes. A v1 da app liga-se a uma só casa (ver [fluxos.md](fluxos.md#7-primeira-utilização)).
- **Tokens:** um por dispositivo, que não expira e se pode revogar. As sessões web expiram. Detalhe em [autenticacao.md](autenticacao.md).

```mermaid
flowchart LR
    android["App Android<br>(Room, lista offline)"] -- "/sync e /api/v1" --> server
    web["App web<br>(sempre online)"] -- "/api/v1" --> server
    subgraph casa["Uma casa"]
        server["Servidor Ktor"] --> db[("PostgreSQL 18<br>CloudNativePG")]
        server --> images[/"Volume de imagens"/]
    end
```

## Servidor

- **Linguagem e framework:** Kotlin na JVM 25, Ktor (Netty) e kotlinx.serialization.
- **Base de dados:** PostgreSQL 18. As migrações são do Flyway, em SQL simples, e são aplicadas no arranque.
- **Acesso à base:** jOOQ, com o código gerado a partir das migrações.
- **API:** REST em `/api/v1`, mais `/sync` para os telemóveis.
- **Imagens:** os ficheiros ficam num volume, atrás de uma interface, para mais tarde se poder passar para S3. Os clientes descarregam-nas quando precisam delas. As rotas e as regras estão em [imagens.md](imagens.md).

## Clientes

- **Percursos:** os percursos que decidem a app, a navegação e as decisões de cada um estão em [fluxos.md](fluxos.md). Os módulos, os dados e o ambiente estão em [clientes.md](clientes.md).
- **Compose Multiplatform:**
  - Android já;
  - web (Wasm) já, sabendo que ainda está em Beta;
  - iOS mais tarde.
- **Código partilhado com o servidor:** no módulo `shared` (Kotlin Multiplatform), que compila para a JVM, o Android e o Wasm. Tem o formato do JSON da API, `Quantity`, `Factor`, `UnitConverter`, `Money` e o relógio da sincronização (`Hlc`), que correm igual no telemóvel, no browser e no servidor.
- **Bibliotecas:**
  - Room KMP para os dados locais do telemóvel;
  - Koin para injeção de dependências;
  - Coil 3 para as imagens;
  - CameraX + ML Kit para ler códigos de barras.
- **Web:** não guarda dados no browser: o que recebe do `/sync` fica em memória, e escreve diretamente pela API.

## Offline

- **Só a lista de compras funciona offline:** acrescentar, remover, riscar, mudar a quantidade e mover itens entre listas, e criar, mudar e apagar listas.
- **Aplicar a lista ao stock** é feito em casa, com rede, num só clique e com valores por omissão. Pode ser desfeito.
- **O stock nunca se escreve offline.** Não há event sourcing.
- **Conflitos:** a última alteração ganha, grupo de campos a grupo de campos, e remover ganha a editar.
- **Tempo real:** não é preciso, mas nunca há leituras sujas.

O protocolo está em [Sincronização](modelo-de-dados.md#sincronização) e as rotas em [lista-de-compras.md](lista-de-compras.md).

## Infraestrutura

- **Cluster:** k3s de um só nó, em NixOS, no host `atlas`, com etcd embutido.
- **Armazenamento:** só há a storage class `local-path`.
- **Deploy:** Flux (GitOps). Os manifestos estão noutro repositório, o `leand12/ruojide`, em `apps/grocy`.
- **Imagem:** feita pelo Jib a partir do Gradle (`./gradlew :server:jib`), sem Docker. Leva o servidor e a app web, e vai para o GHCR (`ghcr.io/leand12/grocy`), público. A etiqueta é `<commit>-<hora do commit>`, em segundos desde 1970: o commit diz de onde vem a imagem, e a hora ordena as etiquetas, o que um hash sozinho não faz.
- **CI:** um GitHub Actions (`.github/workflows/ci.yml`) corre o `./gradlew build` dentro do `nix develop`, com o ambiente do flake, em cada PR e em cada push para o `main`. Só o `main` envia a imagem, para o GHCR não se encher de imagens de ramos que nunca chegam ao cluster. O envio usa o `GITHUB_TOKEN` do workflow, e não um token pessoal.
- **Deploy automático:** o *image automation* do Flux, no `ruojide` (`apps/grocy/image-automation.yaml`). Vê as etiquetas do GHCR, escolhe a do commit mais recente, escreve-a no `deployment.yaml` e faz commit no `main` do `ruojide`. Assim o cluster não precisa de credenciais do GitHub além da deploy key que o Flux já tem (com escrita), e o histórico do `ruojide` continua a dizer que versão corre. Os passos estão no [README](../README.md#deploy).
- **PostgreSQL:** gerido pelo CloudNativePG, com uma `Cluster` de uma instância por casa. O servidor recebe a ligação pela chave `jdbc-uri` do secret que o operador cria (ver [README](../README.md#configuração-do-servidor)).
- **Endereço:** `grocy.ruojide.dev`, pelo Traefik do k3s e com o certificado `*.ruojide.dev` do Let's Encrypt, que já serve as outras apps. Substitui o Grocy original, que corria nesse endereço.
- **Acesso remoto:** o Tailscale, instalado no `atlas` (NixOS) e no telemóvel. O nome aponta para o IP do `atlas` no tailnet, por isso só se chega à app de dentro do tailnet, e o certificado continua a ser o mesmo. Nada fica exposto à internet.
- **Sem backups, por agora:** perder o disco do `atlas` é perder a casa, e por enquanto isso é aceitável. Quando houver, têm de cobrir a base e o volume das imagens.
- **Licença:** MIT. Do Grocy Android (GPL-3.0) continuam a aproveitar-se só ideias, não código.

## Em aberto

- **Backups:** o destino, para a base de dados e para o volume das imagens.
