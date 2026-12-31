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
5. se quiser a imagem, a app pede ao servidor que a importe, e segue sem esperar pela resposta (ver [Ler códigos](clientes.md#ler-códigos)).

### No formulário do produto

Um código também se junta à mão, no formulário do produto (ver [Catálogo](clientes.md#catálogo)). Aí o produto já está escolhido, e a sugestão só completa o código:
- **Quando:** ao sair do campo do código, só num código novo. O Enter, que é como acaba um leitor USB, passa ao campo seguinte e por isso também procura. O mesmo código não se procura duas vezes seguidas.
- **Um código que a casa já tem** não se procura: o campo diz de que produto é ("Esse código já é de «Leite»."), e guardar seria recusado (`409 barcode_taken`).
- **O que preenche:** a marca e o conteúdo, só nos campos vazios, para nunca apagar o que já se escreveu. O conteúdo só entra se a dimensão da embalagem for a do produto, porque vem em g ou ml. Escreve-se na unidade do campo (a de visualização, ou a base numa embalagem que vai para o congelador), e guarda-se o valor exato, sem o arredondamento da conversão.
- **O que diz:** por baixo do campo, "A procurar no Open Food Facts…" e depois o que encontrou ("Open Food Facts: Leite Meio-Gordo · Mimosa · 1 l"), que não conhece o código, ou que não respondeu. Desligado nesta casa, não diz nada: foi a casa que o escolheu.
- **A imagem:** se o Open Food Facts a tiver, aparece "Importar a imagem do Open Food Facts", marcado por omissão. Importa-se depois de guardar, porque a importação precisa do código, e sem a esperar, como ao ler um código (ver [Ler códigos](clientes.md#ler-códigos)): o painel fecha quando o código fica guardado, e a foto aparece com a sincronização seguinte. Se falhar, o código fica na mesma.

Preencher sem perguntar segue o percurso de ler um código, que também pede logo a sugestão (ver [fluxos](fluxos.md#3-ler-um-código)). Um botão para procurar seria mais um passo para o caso comum, e só nos campos vazios a sugestão nunca estraga nada.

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
- **Tempo:** 5 segundos para ligar e para chegarem os cabeçalhos, e 20 segundos para o pedido inteiro, até ao fim do corpo, sem seguir redirecionamentos. Passado o prazo, o pedido cancela-se, e a resposta é `502 open_food_facts_unavailable`.
  - **Porquê o prazo inteiro:** o limite do `HttpClient` só conta até aos cabeçalhos. O servidor das imagens do Open Food Facts já respondeu `200` e depois não mandou um byte, e a importação ficava pendente durante minutos, a ocupar um pedido no servidor. Os 20 segundos chegam para os 2 MB de uma imagem numa ligação lenta.
  - **A imagem lê-se só até ao limite das imagens** (mais um byte, para a validação a recusar), e o resto não se descarrega.
- **Testes:** o cliente é o `HttpClient` do próprio Java, atrás da interface `OpenFoodFacts`, e os testes usam uma versão falsa, sem ir à rede. Os pedidos HTTP, os prazos e o limite da imagem testam-se contra um servidor local (`OffTest`).

## Privacidade e configuração

Procurar no Open Food Facts envia para fora os códigos que a casa lê ou escreve. Só se pede quando a app o pede, para um código desconhecido.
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
