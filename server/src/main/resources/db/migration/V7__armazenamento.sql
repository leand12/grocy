-- Armazenamento (docs/modelo-de-dados.md: Armazenamento): o estado de um lote é o tipo de armazenamento do
-- sítio onde está, e a validade de um lote fechado depende dele.

CREATE TYPE storage_kind AS ENUM ('ambient', 'fridge', 'freezer');

-- Por omissão, ambient: a despensa, um armário.
ALTER TABLE location ADD COLUMN storage storage_kind NOT NULL DEFAULT 'ambient';

-- Como se arruma o que se compra com este código: o saco de cebola picada vai para o congelador. NULL segue o produto.
ALTER TABLE product_barcode ADD COLUMN storage storage_kind;

-- As regras de validade têm um evento por tipo de armazenamento, mais o de aberto. As de localização ficam
-- com lot_event: purchase (onde se guarda) e open (para onde vai depois de aberto).
CREATE TYPE due_event AS ENUM ('ambient', 'fridge', 'freezer', 'open');

-- Até aqui as localizações eram todas ambient, por isso a validade ao comprar passa a ser a de ambient.
ALTER TABLE due_rule
    ALTER COLUMN event TYPE due_event USING (CASE event WHEN 'purchase' THEN 'ambient' ELSE event::text END)::due_event;

-- Uma versão nova para cada regra, para os telemóveis receberem o evento novo no próximo pull.
UPDATE due_rule SET days = days;
