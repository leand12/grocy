-- O nome de um produto é único entre irmãos (docs/catalogo.md, Variedades): entre os produtos sem pai, e dentro de
-- cada família. Uma variedade mostra-se sempre com a família antes ("Licor › Café"), por isso pode ter o nome de
-- um produto de outra família, ou de um produto simples.
DROP INDEX product_name_key;
CREATE UNIQUE INDEX product_root_name_key ON product (lower(name)) WHERE parent_id IS NULL;
CREATE UNIQUE INDEX product_variety_name_key ON product (parent_id, lower(name)) WHERE parent_id IS NOT NULL;
