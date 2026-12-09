-- Congelado (docs/modelo-de-dados.md: Congelado): um estado do lote, como aberto, e não um produto nem
-- uma localização. Congelar e descongelar são operações, com regras de validade e de localização próprias.

-- As regras: freeze serve também para comprar uma embalagem que já vem congelada.
ALTER TYPE lot_event ADD VALUE 'freeze';
ALTER TYPE lot_event ADD VALUE 'thaw';

-- Os movimentos: congelar e descongelar criam um lote novo, como abrir.
ALTER TYPE movement_kind ADD VALUE 'freeze';
ALTER TYPE movement_kind ADD VALUE 'thaw';

-- NULL = não congelado. Independente de opened_on: um saco aberto pode estar congelado.
ALTER TABLE stock_lot ADD COLUMN frozen_on date;

-- A embalagem vem congelada (o saco de cebola picada): o lote comprado com este código entra congelado.
ALTER TABLE product_barcode ADD COLUMN frozen boolean NOT NULL DEFAULT false;
