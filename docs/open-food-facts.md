# Open Food Facts

Quando se lê um código que a casa ainda não conhece, o servidor pode procurá-lo no [Open Food Facts](https://world.openfoodfacts.org), a base de dados pública de produtos, e sugerir o nome, a marca, o conteúdo da embalagem e a imagem.

O código está em `server/src/main/kotlin/…/off/`.

## Rotas

Exigem token e ficam em `/api/v1`.

| Rota | O que faz |
|---|---|
| `GET /barcodes/{code}/open-food-facts` | A sugestão para um código |
| `POST /products/{id}/barcodes/{barcodeId}/image/open-food-facts` | Descarrega a imagem da embalagem e associa-a ao código |

## Só sugere

O Open Food Facts diz "Leite Meio-Gordo Mimosa 1 L"; aqui há um produto genérico ("Leite meio-gordo") com várias marcas. Por isso o servidor não cria nada sozinho, e o fluxo na app é este:
1. lê-se um código; `GET /barcodes/{code}` responde `404 barcode_not_found`;
2. a app pede a sugestão ao Open Food Facts;
3. o utilizador escolhe o produto genérico (um que já existe, ou um novo, com o nome e a dimensão sugeridos);
4. a app cria o código nesse produto, com a marca e o `packQty` sugeridos (ver [catálogo](catalogo.md#códigos-de-barras));
5. se quiser a imagem, a app pede ao servidor que a importe.

## A sugestão

`{code, name, brand, quantity, dimension, packQty, imageUrl}`:
- **`name`:** o nome em português; sem ele, o inglês; sem nenhum dos dois, o da língua principal do produto (o `product_name`). A app só existe em pt-PT, por isso a ordem é fixa. Se um dia houver mais línguas, a primeira passa a ser a da app.
- **`brand`:** a primeira das marcas.
- **`quantity`:** o texto da embalagem, tal como o Open Food Facts o escreve ("1 l", "6 x 125 g").
- **`dimension` e `packQty`:** vêm do `product_quantity`, só se a unidade for `g` ou `ml`, que são as unidades base (`mass` ou `volume`). Noutra unidade, ou sem ela, ficam a NULL. O número lê-se como texto decimal, sem passar por vírgula flutuante.
- **`imageUrl`:** a imagem da frente da embalagem, só para mostrar; para a guardar, usa-se a importação.

## Importar a imagem

`POST …/image/open-food-facts` procura o código do registo no Open Food Facts, descarrega a imagem e associa-a ao código, com as mesmas regras das [imagens](imagens.md) (formato, até 2 MB, ficheiros iguais guardados uma só vez).
- **Origem:** só se descarrega de `*.openfoodfacts.org`, por HTTPS. O endereço vem de uma resposta da API, e não do utilizador, mas assim o servidor nunca é levado a pedir outro endereço.
- **Sem imagem:** se o Open Food Facts não tiver imagem, a resposta é `404 off_image_not_found`.

## Pedidos

- **API:** a v2 (`/api/v2/product/{code}.json`), só com os campos que interessam. O endereço base vem de `OPEN_FOOD_FACTS_URL` (por omissão, `https://world.openfoodfacts.org`).
- **Identificação:** cada pedido leva o `User-Agent` `leand12-grocy/1.0 (+https://github.com/leand12/grocy)`, como o Open Food Facts pede.
- **Tempo:** 5 segundos de limite, sem seguir redirecionamentos. Se não responder, a resposta é `502 open_food_facts_unavailable`.
- **Testes:** o cliente é o `HttpClient` do próprio Java, atrás da interface `OpenFoodFacts`, e os testes usam uma versão falsa, sem ir à rede.

## Privacidade e configuração

Procurar no Open Food Facts envia para fora os códigos que a casa lê. Só se pede quando a app o pede, para um código desconhecido.
- **Ligado por omissão:** `OPEN_FOOD_FACTS_ENABLED=false` desliga-o numa casa que não o queira. Nesse caso, as rotas respondem `404 open_food_facts_disabled`.
- **Internet:** o servidor precisa de acesso à internet para isto funcionar (ver o [README](../README.md#configuração-do-servidor)).

## Erros

| Código | Estado | Quando |
|---|---|---|
| `off_product_not_found` | 404 | o Open Food Facts não conhece o código |
| `off_image_not_found` | 404 | o Open Food Facts não tem imagem do código |
| `open_food_facts_disabled` | 404 | está desligado nesta casa |
| `open_food_facts_unavailable` | 502 | o Open Food Facts não respondeu, ou respondeu com um erro |
| `invalid_barcode` | 400 | o código tem espaços ou mais de 64 caracteres |
| `barcode_not_found` | 404 | o código não existe, ou não é do produto |
