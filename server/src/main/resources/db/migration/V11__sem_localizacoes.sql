-- Sem localizações (docs/modelo-de-dados.md, Armazenamento): o lote guarda o sítio onde está, um de três
-- (Despensa, Frigorífico, Congelador), e saem as localizações e as preferências de sítio dos produtos.

-- O sítio de um lote que já existe é o tipo da localização onde estava, ou o que o perfil pedia.
ALTER TABLE stock_lot ADD COLUMN storage storage_kind;
UPDATE stock_lot AS lot
SET storage = coalesce((SELECT storage FROM location WHERE id = lot.location_id), lot.required_storage, 'ambient');
ALTER TABLE stock_lot
    ALTER COLUMN storage SET NOT NULL,
    DROP COLUMN location_id,
    DROP COLUMN open_location_id;

-- O perfil já diz o sítio à entrada e depois de aberto. O tipo lot_event só servia estas regras.
DROP TABLE location_rule;
DROP TYPE lot_event;
DROP TABLE location;

-- Os telemóveis voltam a descarregar a casa (FORMAT 3), por isso os apagamentos destas tabelas já não servem.
DELETE FROM sync_tombstone WHERE entity IN ('location', 'location_rule');
