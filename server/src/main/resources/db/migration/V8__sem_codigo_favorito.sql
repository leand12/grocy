-- Sem código favorito (docs/modelo-de-dados.md: Produtos e códigos de barras): o código preferido passa a
-- ser o último comprado, porque comprar na ficha escolhe a embalagem. A FK (id, favorite_barcode_id) vai com
-- a coluna. Os telemóveis ignoram o campo que ainda têm guardado, por isso não precisam de versões novas.

ALTER TABLE product DROP COLUMN favorite_barcode_id;
