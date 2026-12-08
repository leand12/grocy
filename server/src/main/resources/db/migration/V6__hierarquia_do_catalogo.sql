-- Hierarquia do catálogo (docs/modelo-de-dados.md: Categorias, Variedades e Valores herdados): as categorias
-- em árvore, as variedades de um só nível e as regras de validade e de localização, herdadas ao vivo.

-- O que acontece a um lote e lhe pode dar validade ou localização. Congelar, descongelar e cozinhar
-- entram mais tarde como valores novos.
CREATE TYPE lot_event AS ENUM ('purchase', 'open');

-- ═════════════════════════════ Categorias ═════════════════════════════

ALTER TABLE category
    -- NULL numa raiz. RESTRICT: o serviço passa as filhas para a categoria de cima antes de apagar.
    ADD COLUMN parent_id       uuid REFERENCES category,
    -- NULL herda da categoria de cima.
    ADD COLUMN due_kind        due_kind,
    -- Sugestões para um produto novo: só se copiam ao criar, porque dão significado às quantidades.
    ADD COLUMN dimension       unit_dimension,
    ADD COLUMN display_unit_id uuid REFERENCES unit,
    ADD COLUMN stock_mode      stock_mode,
    -- Os ciclos maiores recusa-os o serviço.
    ADD CONSTRAINT category_not_own_parent CHECK (parent_id <> id),
    ADD CONSTRAINT category_unit_needs_dimension CHECK (display_unit_id IS NULL OR dimension IS NOT NULL);
CREATE INDEX ON category (parent_id);

-- ═════════════════════════════ Variedades ═════════════════════════════

-- A validade e a localização passam para as regras, e o due_kind a NULL herda (do pai, depois da categoria).
ALTER TABLE product
    DROP COLUMN default_location_id,
    DROP COLUMN default_due_days,
    DROP COLUMN default_due_days_after_open,
    ALTER COLUMN due_kind DROP NOT NULL,
    ALTER COLUMN due_kind DROP DEFAULT;

-- Um só nível: o pai não tem pai, e a família tem a mesma dimensão e o mesmo modo. A FK aponta para
-- (id, is_root, ...) com parent_is_root sempre true, por isso o pai tem de ser uma raiz; e um produto
-- com variedades não passa a variedade, porque o is_root dele deixaria de bater com o das variedades.
-- Sem ação: a FK verifica-se no fim da instrução, por isso um só UPDATE muda a família inteira.
ALTER TABLE product
    ADD COLUMN parent_id      uuid,
    ADD COLUMN is_root        boolean GENERATED ALWAYS AS (parent_id IS NULL) STORED,
    ADD COLUMN parent_is_root boolean GENERATED ALWAYS AS (CASE WHEN parent_id IS NOT NULL THEN true END) STORED,
    ADD CONSTRAINT product_family_key UNIQUE (id, is_root, dimension, stock_mode),
    ADD CONSTRAINT product_parent_fkey FOREIGN KEY (parent_id, parent_is_root, dimension, stock_mode)
        REFERENCES product (id, is_root, dimension, stock_mode),
    -- Uma variedade usa a categoria do pai.
    ADD CONSTRAINT product_variety_without_category CHECK (parent_id IS NULL OR category_id IS NULL);
CREATE INDEX ON product (parent_id);

-- ═════════════════════════════ Regras dos lotes ═════════════════════════════

-- Sem linha, herda. days NULL quer dizer "sem validade" (o sal numa categoria com 365 dias).
CREATE TABLE due_rule (
    id          uuid        PRIMARY KEY DEFAULT uuidv7(),
    product_id  uuid        REFERENCES product ON DELETE CASCADE,
    category_id uuid        REFERENCES category ON DELETE CASCADE,
    event       lot_event   NOT NULL,
    days        integer     CHECK (days >= 0),
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    version     bigint      NOT NULL,
    CHECK (num_nonnulls(product_id, category_id) = 1),
    UNIQUE (product_id, event),
    UNIQUE (category_id, event)
);
CREATE INDEX ON due_rule (category_id);

-- Sem linha, herda. location_id NULL quer dizer "sem localização" na compra e "fica onde está" ao abrir.
-- Apagar a localização apaga a regra, e o produto volta a herdar.
CREATE TABLE location_rule (
    id          uuid        PRIMARY KEY DEFAULT uuidv7(),
    product_id  uuid        REFERENCES product ON DELETE CASCADE,
    category_id uuid        REFERENCES category ON DELETE CASCADE,
    event       lot_event   NOT NULL,
    location_id uuid        REFERENCES location ON DELETE CASCADE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    version     bigint      NOT NULL,
    CHECK (num_nonnulls(product_id, category_id) = 1),
    UNIQUE (product_id, event),
    UNIQUE (category_id, event)
);
CREATE INDEX ON location_rule (category_id);
CREATE INDEX ON location_rule (location_id);

CALL sync_enable('due_rule');
CALL sync_enable('location_rule');
