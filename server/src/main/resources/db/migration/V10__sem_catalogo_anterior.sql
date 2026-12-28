-- Sai o catálogo anterior aos perfis (docs/catalogo.md, Conservação), e com ele o que só servia os
-- clientes 0.1.0. Ainda não há dados reais: o que só esse catálogo usava apaga-se, sem se converter.

-- As regras são só dos produtos. As das categorias valiam apenas para os produtos sem perfil.
-- Apagar a coluna apaga também o CHECK do dono, o UNIQUE e o índice dela.
DELETE FROM due_rule WHERE category_id IS NOT NULL;
DELETE FROM location_rule WHERE category_id IS NOT NULL;
ALTER TABLE due_rule DROP COLUMN category_id, ALTER COLUMN product_id SET NOT NULL;
ALTER TABLE location_rule DROP COLUMN category_id, ALTER COLUMN product_id SET NOT NULL;

-- O tipo de uma data é o do rótulo de cada lote (stock_lot.label_kind), que continua a usar o tipo due_kind.
ALTER TABLE product DROP COLUMN due_kind;
ALTER TABLE category DROP COLUMN due_kind;

-- Um produto sem pai tem sempre perfil; numa variedade, NULL segue o pai.
UPDATE product SET profile_key = 'manual' WHERE parent_id IS NULL AND profile_key IS NULL;
ALTER TABLE product ADD CONSTRAINT product_root_has_profile CHECK (parent_id IS NOT NULL OR profile_key IS NOT NULL);

-- O perfil do código já diz como se arruma a embalagem.
ALTER TABLE product_barcode DROP COLUMN storage;

-- Uma data sem origem (legacy_on) vinha de um cliente 0.1.0. Era uma data por confirmar, como a de um
-- rótulo de tipo desconhecido, por isso passa a ser isso.
UPDATE stock_lot
SET label_date = legacy_on,
    label_precision = 'day',
    due_reason = CASE WHEN due_reason = 'legacy' THEN 'unknown' ELSE due_reason END
WHERE legacy_on IS NOT NULL;
ALTER TABLE stock_lot
    DROP COLUMN legacy_on,
    DROP CONSTRAINT stock_lot_due_reason_check,
    ADD CONSTRAINT stock_lot_due_reason_check
        CHECK (due_reason IN ('use_by', 'best_before', 'unknown', 'review', 'open', 'thaw', 'frozen'));
