# Autenticação

As contas são próprias de cada casa (uma instância por casa, ver [arquitetura](arquitetura.md#casas-e-utilizadores)).
Todos os utilizadores de uma casa têm as mesmas permissões.
As tabelas `app_user`, `user_password` e `auth_token` estão descritas em [Utilizadores e acesso](modelo-de-dados.md#utilizadores-e-acesso). O código está em `server/src/main/kotlin/…/auth/`.

## Primeiro utilizador

Enquanto não houver utilizadores, o servidor escreve no log, ao arrancar, um código de configuração:

```
Ainda não há utilizadores. Código para criar o primeiro: JJDY-BKNK-55RA-J221
```

- **O que é:** 16 caracteres Crockford base32, ou seja, 80 bits. É gerado em cada arranque e fica só em memória. Aceita-se com ou sem hífenes, em maiúsculas ou minúsculas.
- **Quem o pode usar:** só quem tem acesso aos logs (no Kubernetes, `kubectl logs`). Assim, ninguém na rede consegue apoderar-se de uma instância acabada de instalar.
- **Como se usa:** `POST /api/v1/setup` com o código e os dados do utilizador cria o primeiro utilizador. A seguir faz-se login normalmente.
- **Depois disso deixa de servir:** quando já existe algum utilizador, o setup responde `409 setup_done`. A criação bloqueia a tabela `app_user`, por isso dois pedidos ao mesmo tempo não criam dois "primeiros" utilizadores.
- **Os seguintes:** os outros utilizadores são criados por quem já tem conta (`POST /api/v1/users`).

## Passwords

- **Algoritmo:** Argon2id (Bouncy Castle, só em Java) no formato PHC, igual ao da libargon2. Um teste confirma que um hash gerado pela ferramenta `argon2` é aceite.
- **Parâmetros:** o mínimo recomendado pela OWASP, ou seja, 19 MiB de memória, 2 iterações e 1 via de paralelismo. Ficam guardados em cada hash; se mudarem, o hash é refeito no login seguinte.
- **Regras:** entre 8 e 256 caracteres, sem regras de composição, como recomenda o NIST.
- **Acentos:** antes de calcular o hash, a password é normalizada em NFKC. Um "é" escrito como um só carácter ou como "e" + acento combinante dá o mesmo resultado, seja no Android ou no browser.
- **Respostas iguais:** um utilizador inexistente, uma password errada e uma conta desativada dão a mesma resposta (`401 invalid_credentials`). Quando o utilizador não existe, o servidor verifica a password contra um hash falso, para o tempo de resposta não denunciar que nomes existem.

## Tokens

Os dois tipos vivem em `auth_token`:

| | Dispositivo (`device`) | Sessão web (`web`) |
|---|---|---|
| Quem usa | App Android | App web |
| Como se envia | `Authorization: Bearer <token>` | cookie `session` |
| Validade | Não expira; revoga-se | 30 dias, contados desde o último uso |
| Nome | Indicado no login ("Pixel do Leandro"), até 100 caracteres | O User-Agent do browser, até 512 caracteres |

- **Formato:** 256 bits aleatórios em base64url, ou seja, 43 caracteres. O token só aparece na resposta do login; a base de dados guarda apenas o SHA-256. Não leva sal: o valor já é aleatório, e assim pode ser procurado diretamente pelo hash.
- **Nome de uma sessão web:** guarda-se o User-Agent quase inteiro, porque as apps tiram dele o browser e o sistema ("Edge em Windows"), e o browser vem no fim (`… Safari/537.36 Edg/131.0.0.0`).
- **Validação:** um token é válido se existe, não foi revogado, não expirou e o utilizador não está desativado.
- **Último uso:** `last_used_at` é atualizado no máximo uma vez a cada 5 minutos por token, para não escrever na base em cada pedido. Numa sessão web, essa mesma escrita estende a validade por mais 30 dias.

### Revogar

| Ação | Efeito |
|---|---|
| Logout | Revoga o token atual. Numa sessão web, também apaga o cookie. |
| Revogar um dispositivo ou sessão | Só funciona com os tokens do próprio utilizador. Com o token de outra pessoa a resposta é `404`. |
| Mudar a password | Revoga todos os outros tokens do utilizador; o token que fez o pedido continua válido. |
| Desativar um utilizador | Revoga todos os tokens dele, e reativá-lo não os devolve. Ninguém se pode desativar a si próprio. |

Os tokens revogados e expirados ficam na tabela até à limpeza seguinte, que corre de 6 em 6 horas e os apaga (ver [Limpezas](lista-de-compras.md#limpezas)).

### Cookie da sessão web

O cookie `session` leva o token, com `Max-Age` de 30 dias, `Path=/`, `HttpOnly` e `SameSite=Strict`. Também leva `Secure` quando o pedido chega por HTTPS.

- **`HttpOnly`:** o JavaScript não consegue ler o cookie.
- **`SameSite=Strict`:** o browser não envia o cookie em pedidos iniciados por outro site. É esta a proteção contra CSRF, por isso não há token CSRF. A condição é que a app web seja servida a partir do mesmo domínio que a API.
- **`Secure`:** decidido pelo esquema do pedido. Atrás do ingress, o pedido só aparece como HTTPS se `TRUST_PROXY_HEADERS=true`.

## Limite de tentativas

Os dois logins e o setup partilham um limite de 10 pedidos por minuto por IP. Acima disso, a resposta é `429`.

Atrás do ingress é preciso `TRUST_PROXY_HEADERS=true`, para o IP vir do `X-Forwarded-For`; sem isso, todos os pedidos parecem vir do ingress e partilham o mesmo limite. Essa opção só se liga atrás de um proxy de confiança: caso contrário, qualquer cliente pode mentir sobre o seu IP e sobre o esquema (HTTPS).

## Rotas

Tudo em `/api/v1` exige token, exceto as rotas marcadas como públicas. O `/health` também é público.

| Rota | Acesso | Resposta |
|---|---|---|
| `GET /setup` | público | `{required}` |
| `POST /setup` | público, com limite | `201` + utilizador |
| `POST /auth/login` | público, com limite | `{token, tokenId, user}` |
| `POST /auth/web/login` | público, com limite | cookie + `{user, tokenId, kind}` |
| `GET /auth/me` | token | `{user, tokenId, kind}` |
| `POST /auth/logout` | token | `204` |
| `GET /auth/tokens` | token | dispositivos e sessões ativos, com `current` no que fez o pedido |
| `DELETE /auth/tokens/{id}` | token | `204` |
| `PUT /auth/password` | token | `204` |
| `GET /users` | token | lista |
| `POST /users` | token | `201` + utilizador |
| `PUT /users/{id}/disabled` | token | utilizador |

### Erros

Os erros vêm em JSON, como `{"code": "...", "message": "..."}`. O cliente traduz pelo `code`; a `message` é para quem está a depurar.

| Código | Estado | Quando |
|---|---|---|
| `invalid_credentials` | 401 | login falhado |
| `invalid_setup_code` | 403 | código de configuração errado |
| `setup_done` | 409 | setup depois de já haver utilizadores |
| `wrong_password` | 403 | password atual errada ao mudar a password |
| `weak_password` | 400 | menos de 8 ou mais de 256 caracteres |
| `invalid_username` | 400 | não segue `^[a-z0-9._-]{2,32}$`, já depois de passar a minúsculas |
| `invalid_display_name` | 400 | nome vazio ou com mais de 100 caracteres |
| `username_taken` | 409 | nome de utilizador repetido |
| `cannot_disable_self` | 400 | um utilizador a tentar desativar-se a si próprio |
| `token_not_found`, `user_not_found` | 404 | o token ou o utilizador não existe |
| `invalid_id`, `bad_request` | 400 | identificador ou JSON inválido |

O `401` sem token (ou com um token inválido) é a resposta normal do Ktor, sem corpo e com o cabeçalho `WWW-Authenticate: Bearer`. Quando o limite de tentativas é ultrapassado, a resposta é `429`, com o cabeçalho `Retry-After`.
