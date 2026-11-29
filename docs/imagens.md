# Imagens

As imagens dos produtos sem código (a fruta), das embalagens (os códigos de barras) e das receitas.
A tabela `image` e as regras da imagem mostrada estão no [modelo de dados](modelo-de-dados.md#produtos-e-códigos-de-barras). Este documento descreve as rotas, onde ficam os ficheiros e as regras que o serviço aplica.

O código está em `server/src/main/kotlin/…/images/`.

## Rotas

Todas exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET /images/{id}` | O ficheiro da imagem |
| `PUT/DELETE /products/{id}/image` | A imagem de um produto |
| `PUT/DELETE /products/{id}/barcodes/{barcodeId}/image` | A imagem de uma embalagem |
| `PUT/DELETE /recipes/{id}/image` | A imagem de uma receita |

**Enviar:**
- **O corpo é o próprio ficheiro:** o `PUT` guarda a imagem e associa-a numa só operação, por isso não ficam imagens soltas. Responde `200` com `{id, contentType, byteSize, width, height}`.
- **Tirar:** o `DELETE` tira a imagem ao registo e responde `204`. A imagem fica, se outro registo a usar; senão, a [limpeza](lista-de-compras.md#limpezas) apaga-a.
- **Ver:** o `imageId` aparece no produto, no código e na receita. O telemóvel recebe-o na sincronização, e descarrega a imagem quando precisa dela.

**Servir:** o mesmo id é sempre o mesmo ficheiro, por isso a resposta leva `Cache-Control: private, max-age=31536000, immutable` e um `ETag` com o SHA-256. Um pedido com `If-None-Match` igual responde `304`.

## Regras

- **Formatos:** JPEG, PNG ou WebP. O tipo vem dos primeiros bytes do ficheiro, e não do `Content-Type` do pedido (`400 unsupported_image`).
- **Tamanho:** até 2 MB e 4096 px de lado (`400 image_too_large`). As apps reduzem as fotografias antes de enviar; o servidor guarda o ficheiro tal como vem, sem o converter. Assim, não precisa de bibliotecas de imagem, e o WebP e a transparência dos PNG mantêm-se.
- **Dimensões:** a largura e a altura leem-se do cabeçalho do ficheiro, sem o descodificar.
- **Ficheiros iguais:** guardam-se uma só vez. O mesmo ficheiro numa embalagem e no produto usa a mesma imagem, porque o SHA-256 é único.

## Onde ficam os ficheiros

- **Interface:** `ImageStore` esconde onde ficam, para mais tarde se poder passar para S3. Hoje, `FileImageStore` guarda um ficheiro por imagem, com o id como nome, na pasta `IMAGES_DIR` (no Kubernetes, um volume; ver o [README](../README.md#configuração-do-servidor)).
- **Escrita:** é atómica (um ficheiro temporário que muda de nome), e é a última coisa antes do commit, para um pedido recusado não deixar o ficheiro para trás.
- **Fila de escrita:** associar uma imagem entra logo na [fila de escrita](lista-de-compras.md#fila-de-escrita), como a limpeza. Assim, a limpeza nunca apaga uma imagem que está a ser associada, nem um ficheiro escrito antes do commit.
- **Limpeza:** apaga as imagens que nenhum produto, embalagem ou receita usa, e os ficheiros que não têm linha na base (por exemplo, quando o commit falhou depois de escrever o ficheiro). Os ficheiros só se apagam depois do commit.
- **Backups:** o volume das imagens tem de entrar nos backups, com a base de dados (ver [Em aberto](arquitetura.md#em-aberto)).

## Erros

| Código | Estado | Quando |
|---|---|---|
| `unsupported_image` | 400 | o ficheiro não é JPEG, PNG nem WebP |
| `image_too_large` | 400 | mais de 2 MB, ou mais de 4096 px de lado |
| `image_not_found` | 404 | a imagem não existe |
| `product_not_found`, `barcode_not_found`, `recipe_not_found` | 404 | o registo não existe (o código tem de ser do produto) |

O [Open Food Facts](open-food-facts.md#importar-a-imagem) também importa imagens de embalagens, com estas mesmas regras.
