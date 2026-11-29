-- As listas também se editam offline: tal como nos itens, field_clock guarda o HLC da última
-- alteração de cada campo ("a última ganha", campo a campo). Ver docs/lista-de-compras.md.

ALTER TABLE shopping_list
    ADD COLUMN field_clock jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(field_clock) = 'object');
