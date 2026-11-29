-- Esquema inicial. Uma base de dados por casa: não há household_id.
-- Explicação e regras de negócio em docs/modelo-de-dados.md.

-- ═════════════════════════════ Tipos ═════════════════════════════

CREATE TYPE unit_dimension        AS ENUM ('mass', 'volume', 'count');
CREATE TYPE stock_mode            AS ENUM ('quantity', 'presence');
CREATE TYPE due_kind              AS ENUM ('best_before', 'use_by');
CREATE TYPE auth_token_kind       AS ENUM ('device', 'web');
CREATE TYPE movement_kind         AS ENUM ('purchase', 'consume', 'spoil', 'open', 'transfer', 'adjust');
CREATE TYPE list_item_source      AS ENUM ('manual', 'auto');
CREATE TYPE ingredient_stock_rule AS ENUM ('consume', 'check', 'ignore');
CREATE TYPE meal_entry_kind       AS ENUM ('recipe', 'product', 'note');

-- ═════════════════════════ Sincronização ═════════════════════════

CREATE TABLE sync_state (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    version   bigint  NOT NULL DEFAULT 0
);
INSERT INTO sync_state DEFAULT VALUES;

-- Devolve a versão da transação atual, atribuindo uma nova na primeira chamada.
-- O UPDATE bloqueia a linha de sync_state até ao commit: as escritas ficam em fila
-- e as versões tornam-se visíveis pela ordem em que foram atribuídas.
CREATE FUNCTION sync_txn_version() RETURNS bigint
LANGUAGE plpgsql AS $$
DECLARE
    v bigint;
BEGIN
    IF current_setting('app.sync_xid', true) = pg_current_xact_id()::text THEN
        RETURN current_setting('app.sync_version')::bigint;
    END IF;
    UPDATE sync_state SET version = version + 1 RETURNING version INTO v;
    PERFORM set_config('app.sync_xid', pg_current_xact_id()::text, true);
    PERFORM set_config('app.sync_version', v::text, true);
    RETURN v;
END
$$;

CREATE FUNCTION sync_stamp() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.version := sync_txn_version();
    IF TG_OP = 'UPDATE' THEN
        NEW.updated_at := now();
    END IF;
    RETURN NEW;
END
$$;

-- Apagamentos, incluindo os feitos por ON DELETE CASCADE, para os clientes os replicarem.
CREATE TABLE sync_tombstone (
    entity_id  uuid        PRIMARY KEY,
    entity     text        NOT NULL,
    version    bigint      NOT NULL,
    deleted_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON sync_tombstone (version);

CREATE FUNCTION sync_record_delete() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO sync_tombstone (entity_id, entity, version)
    VALUES (OLD.id, TG_TABLE_NAME, sync_txn_version())
    ON CONFLICT (entity_id) DO UPDATE SET version = EXCLUDED.version, deleted_at = now();
    RETURN OLD;
END
$$;

-- Liga uma tabela à sincronização. A tabela tem de ter id, updated_at e version.
CREATE PROCEDURE sync_enable(tbl regclass)
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('CREATE INDEX ON %s (version)', tbl);
    EXECUTE format('CREATE TRIGGER sync_stamp BEFORE INSERT OR UPDATE ON %s
                    FOR EACH ROW EXECUTE FUNCTION sync_stamp()', tbl);
    EXECUTE format('CREATE TRIGGER sync_record_delete AFTER DELETE ON %s
                    FOR EACH ROW EXECUTE FUNCTION sync_record_delete()', tbl);
END
$$;

-- Para as tabelas que não são sincronizadas.
CREATE FUNCTION touch_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END
$$;

-- ═══════════════════════ Utilizadores e acesso ═══════════════════════

CREATE TABLE app_user (
    id           uuid        PRIMARY KEY DEFAULT uuidv7(),
    username     text        NOT NULL UNIQUE CHECK (username ~ '^[a-z0-9._-]{2,32}$'),
    display_name text        NOT NULL CHECK (btrim(display_name) <> ''),
    locale       text        NOT NULL DEFAULT 'pt-PT',
    disabled_at  timestamptz,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    version      bigint      NOT NULL
);

-- Separada de app_user para se poder acrescentar login externo (OIDC) mais tarde.
CREATE TABLE user_password (
    user_id    uuid        PRIMARY KEY REFERENCES app_user ON DELETE CASCADE,
    hash       text        NOT NULL CHECK (hash LIKE '$argon2id$%'),
    changed_at timestamptz NOT NULL DEFAULT now()
);

-- Guarda só o SHA-256 do token. Os tokens de dispositivo não expiram, revogam-se.
CREATE TABLE auth_token (
    id           uuid            PRIMARY KEY DEFAULT uuidv7(),
    user_id      uuid            NOT NULL REFERENCES app_user ON DELETE CASCADE,
    kind         auth_token_kind NOT NULL,
    name         text            NOT NULL,
    token_hash   bytea           NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    created_at   timestamptz     NOT NULL DEFAULT now(),
    last_used_at timestamptz,
    expires_at   timestamptz,
    revoked_at   timestamptz,
    CHECK (kind = 'device' OR expires_at IS NOT NULL)
);
CREATE INDEX ON auth_token (user_id);

-- Operações de sincronização já aplicadas, para um reenvio não as repetir.
CREATE TABLE applied_op (
    op_id      uuid        PRIMARY KEY,
    token_id   uuid        NOT NULL REFERENCES auth_token ON DELETE CASCADE,
    applied_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON applied_op (token_id);

CREATE TABLE user_setting (
    user_id uuid  NOT NULL REFERENCES app_user ON DELETE CASCADE,
    key     text  NOT NULL,
    value   jsonb NOT NULL,
    PRIMARY KEY (user_id, key)
);

CREATE TABLE app_setting (
    key   text  PRIMARY KEY,
    value jsonb NOT NULL
);

-- ═════════════════════════════ Catálogo ═════════════════════════════

-- Com dimensão: converte-se para a unidade base da dimensão com to_base (kg = 1000 g).
-- Sem dimensão: unidade de embalagem (pacote, lata), que só converte via product_unit.
CREATE TABLE unit (
    id           uuid           PRIMARY KEY DEFAULT uuidv7(),
    code         text           UNIQUE,   -- só nas do sistema; o cliente traduz pelo código
    name         text           NOT NULL CHECK (btrim(name) <> ''),
    name_plural  text,
    abbreviation text,
    dimension    unit_dimension,
    to_base      numeric(18,6)  CHECK (to_base > 0),
    is_base      boolean        NOT NULL DEFAULT false,
    is_system    boolean        NOT NULL DEFAULT false,
    sort_order   integer        NOT NULL DEFAULT 0,
    created_at   timestamptz    NOT NULL DEFAULT now(),
    updated_at   timestamptz    NOT NULL DEFAULT now(),
    version      bigint         NOT NULL,
    CHECK ((dimension IS NULL) = (to_base IS NULL)),
    CHECK (NOT is_system OR code IS NOT NULL),
    CHECK (NOT is_base OR (is_system AND to_base = 1))
);
CREATE UNIQUE INDEX unit_name_key ON unit (lower(name));
CREATE UNIQUE INDEX unit_base_per_dimension ON unit (dimension) WHERE is_base;

CREATE TABLE category (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL
);
CREATE UNIQUE INDEX category_name_key ON category (lower(name));

CREATE TABLE location (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL
);
CREATE UNIQUE INDEX location_name_key ON location (lower(name));

CREATE TABLE store (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL
);
CREATE UNIQUE INDEX store_name_key ON store (lower(name));

-- Metadados; o ficheiro fica no volume, em images/{id}.
CREATE TABLE image (
    id           uuid        PRIMARY KEY DEFAULT uuidv7(),
    content_type text        NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    byte_size    integer     NOT NULL CHECK (byte_size > 0),
    width        integer     NOT NULL CHECK (width > 0),
    height       integer     NOT NULL CHECK (height > 0),
    sha256       bytea       NOT NULL UNIQUE CHECK (octet_length(sha256) = 32),
    created_at   timestamptz NOT NULL DEFAULT now()
);

-- Quantidades sempre na unidade base da dimensão (g, ml ou un).
CREATE TABLE product (
    id                          uuid           PRIMARY KEY DEFAULT uuidv7(),
    name                        text           NOT NULL CHECK (btrim(name) <> ''),
    description                 text,
    category_id                 uuid           REFERENCES category ON DELETE SET NULL,
    dimension                   unit_dimension NOT NULL,
    stock_mode                  stock_mode     NOT NULL DEFAULT 'quantity',
    display_unit_id             uuid           NOT NULL REFERENCES unit,
    default_location_id         uuid           REFERENCES location ON DELETE SET NULL,
    min_stock                   numeric(14,3)  CHECK (min_stock > 0),
    keep_in_stock               boolean        NOT NULL DEFAULT false,
    due_kind                    due_kind       NOT NULL DEFAULT 'best_before',
    default_due_days            integer        CHECK (default_due_days >= 0),
    default_due_days_after_open integer        CHECK (default_due_days_after_open >= 0),
    image_id                    uuid           REFERENCES image ON DELETE SET NULL,
    favorite_barcode_id         uuid,          -- FK definida a seguir a product_barcode
    archived_at                 timestamptz,
    created_at                  timestamptz    NOT NULL DEFAULT now(),
    updated_at                  timestamptz    NOT NULL DEFAULT now(),
    version                     bigint         NOT NULL,
    UNIQUE (id, stock_mode),
    CHECK (stock_mode = 'quantity' OR min_stock IS NULL),
    CHECK (stock_mode = 'presence' OR NOT keep_in_stock)
);
CREATE UNIQUE INDEX product_name_key ON product (lower(name));
CREATE INDEX ON product (category_id);
CREATE INDEX ON product (default_location_id);

-- unit_qty × unidade = base_qty × unidade base. Ex.: 1 pacote = 500 g; 60 g = 1 ovo.
CREATE TABLE product_unit (
    id         uuid          PRIMARY KEY DEFAULT uuidv7(),
    product_id uuid          NOT NULL REFERENCES product ON DELETE CASCADE,
    unit_id    uuid          NOT NULL REFERENCES unit,
    unit_qty   numeric(14,3) NOT NULL CHECK (unit_qty > 0),
    base_qty   numeric(14,3) NOT NULL CHECK (base_qty > 0),
    created_at timestamptz   NOT NULL DEFAULT now(),
    updated_at timestamptz   NOT NULL DEFAULT now(),
    version    bigint        NOT NULL,
    UNIQUE (product_id, unit_id)
);
CREATE INDEX ON product_unit (unit_id);

CREATE TABLE product_barcode (
    id         uuid          PRIMARY KEY DEFAULT uuidv7(),
    product_id uuid          NOT NULL REFERENCES product ON DELETE CASCADE,
    code       text          NOT NULL UNIQUE CHECK (code ~ '^\S+$'),
    brand      text,
    label      text,
    pack_qty   numeric(14,3) CHECK (pack_qty > 0),   -- conteúdo da embalagem, em unidade base
    image_id   uuid          REFERENCES image ON DELETE SET NULL,
    created_at timestamptz   NOT NULL DEFAULT now(),
    updated_at timestamptz   NOT NULL DEFAULT now(),
    version    bigint        NOT NULL,
    UNIQUE (product_id, id)
);

-- O favorito tem de ser um código do próprio produto.
ALTER TABLE product
    ADD FOREIGN KEY (id, favorite_barcode_id) REFERENCES product_barcode (product_id, id)
        ON DELETE SET NULL (favorite_barcode_id);

-- ═════════════════════════════ Receitas ═════════════════════════════

CREATE TABLE recipe (
    id           uuid         PRIMARY KEY DEFAULT uuidv7(),
    name         text         NOT NULL CHECK (btrim(name) <> ''),
    instructions text,        -- markdown
    servings     numeric(6,2) NOT NULL DEFAULT 1 CHECK (servings > 0),
    prep_minutes integer      CHECK (prep_minutes >= 0),
    image_id     uuid         REFERENCES image ON DELETE SET NULL,
    source_url   text,
    archived_at  timestamptz,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX recipe_name_key ON recipe (lower(name));

-- consume: conta para o que falta e desconta ao cozinhar; check: só verifica se há; ignore: nada.
-- Em produtos 'presence', consume comporta-se como check.
CREATE TABLE recipe_ingredient (
    id         uuid                  PRIMARY KEY DEFAULT uuidv7(),
    recipe_id  uuid                  NOT NULL REFERENCES recipe ON DELETE CASCADE,
    sort_order integer               NOT NULL DEFAULT 0,
    section    text,
    product_id uuid                  NOT NULL REFERENCES product,
    qty        numeric(14,3)         CHECK (qty > 0),   -- base; NULL = q.b.
    unit_id    uuid                  REFERENCES unit,   -- só para mostrar
    note       text,
    stock_rule ingredient_stock_rule NOT NULL DEFAULT 'consume',
    created_at timestamptz           NOT NULL DEFAULT now(),
    updated_at timestamptz           NOT NULL DEFAULT now(),
    CHECK (qty IS NOT NULL OR unit_id IS NULL)
);
CREATE INDEX ON recipe_ingredient (recipe_id);
CREATE INDEX ON recipe_ingredient (product_id);

-- ═══════════════════════════════ Stock ═══════════════════════════════

-- Os lotes nunca são apagados: um lote esgotado fica com qty = 0 e serve de histórico,
-- incluindo o do último preço. Abrir ou transferir cria sempre um lote novo (source_lot_id).
CREATE TABLE stock_lot (
    id            uuid          PRIMARY KEY DEFAULT uuidv7(),
    product_id    uuid          NOT NULL,
    stock_mode    stock_mode    NOT NULL,   -- cópia de product.stock_mode, mantida pela FK
    location_id   uuid          REFERENCES location ON DELETE SET NULL,
    qty           numeric(14,3) CHECK (qty >= 0),   -- base; 0 = esgotado; NULL = "há" (só presence)
    due_date      date,
    opened_on     date,         -- NULL = fechado
    purchased_on  date,
    store_id      uuid          REFERENCES store ON DELETE SET NULL,
    barcode_id    uuid,         -- marca comprada, informativo
    price         numeric(10,2) CHECK (price >= 0),
    price_per_qty numeric(14,3) CHECK (price_per_qty > 0),   -- NULL com preço = preço do lote inteiro
    source_lot_id uuid          REFERENCES stock_lot ON DELETE SET NULL,
    note          text,
    created_at    timestamptz   NOT NULL DEFAULT now(),
    updated_at    timestamptz   NOT NULL DEFAULT now(),
    version       bigint        NOT NULL,
    FOREIGN KEY (product_id, stock_mode) REFERENCES product (id, stock_mode) ON UPDATE CASCADE,
    FOREIGN KEY (product_id, barcode_id) REFERENCES product_barcode (product_id, id)
        ON DELETE SET NULL (barcode_id),
    CHECK ((stock_mode = 'quantity' AND qty IS NOT NULL)
        OR (stock_mode = 'presence' AND (qty IS NULL OR qty = 0))),
    CHECK (price_per_qty IS NULL OR price IS NOT NULL)
);
CREATE INDEX ON stock_lot (product_id);
CREATE INDEX ON stock_lot (location_id);
CREATE INDEX ON stock_lot (source_lot_id);
CREATE INDEX stock_lot_last_price_idx ON stock_lot (product_id, barcode_id, store_id, purchased_on DESC)
    WHERE price IS NOT NULL AND source_lot_id IS NULL;

-- Uma ação do utilizador (aplicar lista, cozinhar, abrir…), desfeita de uma vez.
CREATE TABLE stock_batch (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    user_id    uuid        REFERENCES app_user ON DELETE SET NULL,
    recipe_id  uuid        REFERENCES recipe ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    undone_at  timestamptz
);

-- Para desfazer: se lot.qty ainda é qty_after, volta a qty_before (por ordem inversa de id).
CREATE TABLE stock_movement (
    id         uuid          PRIMARY KEY DEFAULT uuidv7(),
    batch_id   uuid          NOT NULL REFERENCES stock_batch ON DELETE CASCADE,
    lot_id     uuid          NOT NULL REFERENCES stock_lot ON DELETE CASCADE,
    kind       movement_kind NOT NULL,
    qty_before numeric(14,3) CHECK (qty_before >= 0),   -- NULL = "há" (presence)
    qty_after  numeric(14,3) CHECK (qty_after >= 0),
    CHECK (qty_before IS DISTINCT FROM qty_after)
);
CREATE INDEX ON stock_movement (batch_id);
CREATE INDEX ON stock_movement (lot_id);

-- ═════════════════════════ Lista de compras ═════════════════════════

-- A loja da lista é a que fica nos lotes quando a lista é aplicada.
CREATE TABLE shopping_list (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    store_id   uuid        REFERENCES store ON DELETE SET NULL,
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version    bigint      NOT NULL
);

-- Única tabela escrita offline. O id vem normalmente do telemóvel.
-- field_clock: HLC da última alteração de cada campo ("a última ganha", campo a campo).
CREATE TABLE shopping_list_item (
    id               uuid             PRIMARY KEY DEFAULT uuidv7(),
    list_id          uuid             NOT NULL REFERENCES shopping_list ON DELETE CASCADE,
    product_id       uuid             REFERENCES product ON DELETE CASCADE,
    free_text        text             CHECK (btrim(free_text) <> ''),
    qty              numeric(14,3)    CHECK (qty > 0),   -- base
    unit_id          uuid             REFERENCES unit ON DELETE SET NULL,   -- unidade em que foi escrita
    note             text,
    source           list_item_source NOT NULL DEFAULT 'manual',
    in_cart          boolean          NOT NULL DEFAULT false,
    carted_at        timestamptz,
    carted_by        uuid             REFERENCES app_user ON DELETE SET NULL,
    barcode_id       uuid,            -- código lido ao riscar
    price            numeric(10,2)    CHECK (price >= 0),
    price_per_qty    numeric(14,3)    CHECK (price_per_qty > 0),
    applied_batch_id uuid             REFERENCES stock_batch,   -- aplicado ao stock; desfazer limpa-o
    field_clock      jsonb            NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(field_clock) = 'object'),
    created_by       uuid             REFERENCES app_user ON DELETE SET NULL,
    created_at       timestamptz      NOT NULL DEFAULT now(),
    updated_at       timestamptz      NOT NULL DEFAULT now(),
    version          bigint           NOT NULL,
    FOREIGN KEY (product_id, barcode_id) REFERENCES product_barcode (product_id, id)
        ON DELETE SET NULL (barcode_id),
    CHECK (num_nonnulls(product_id, free_text) = 1),
    CHECK (product_id IS NOT NULL OR (qty IS NULL AND unit_id IS NULL AND barcode_id IS NULL)),
    CHECK (source = 'manual' OR product_id IS NOT NULL),
    CHECK (in_cart = (carted_at IS NOT NULL)),
    CHECK (price_per_qty IS NULL OR price IS NOT NULL),
    CHECK (applied_batch_id IS NULL OR in_cart)
);
CREATE INDEX ON shopping_list_item (list_id);
CREATE INDEX ON shopping_list_item (product_id);
CREATE INDEX ON shopping_list_item (applied_batch_id);
-- Um só item automático por produto, em todas as listas, para mover não o duplicar.
CREATE UNIQUE INDEX shopping_list_item_one_auto_per_product ON shopping_list_item (product_id)
    WHERE source = 'auto' AND applied_batch_id IS NULL;

-- ═════════════════════════ Plano de refeições ═════════════════════════

CREATE TABLE meal_slot (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX meal_slot_name_key ON meal_slot (lower(name));

-- Ciclo de week_count semanas a começar em starts_on (semana A). ends_on é exclusivo.
-- Só uma rotação ativa em cada data.
CREATE TABLE meal_rotation (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    week_count smallint    NOT NULL CHECK (week_count BETWEEN 1 AND 8),
    starts_on  date        NOT NULL CHECK (extract(isodow FROM starts_on) = 1),
    ends_on    date        CHECK (ends_on > starts_on),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (id, week_count),
    EXCLUDE USING gist ((daterange(starts_on, ends_on)) WITH &&)
);

CREATE TABLE meal_rotation_entry (
    id          uuid            PRIMARY KEY DEFAULT uuidv7(),
    rotation_id uuid            NOT NULL,
    week_count  smallint        NOT NULL,   -- cópia de meal_rotation.week_count, mantida pela FK
    week_index  smallint        NOT NULL,   -- 0 = semana A
    weekday     smallint        NOT NULL CHECK (weekday BETWEEN 1 AND 7),   -- ISO: 1 = segunda
    slot_id     uuid            NOT NULL REFERENCES meal_slot,
    kind        meal_entry_kind NOT NULL,
    recipe_id   uuid            REFERENCES recipe,
    servings    numeric(6,2)    CHECK (servings > 0),
    product_id  uuid            REFERENCES product,
    qty         numeric(14,3)   CHECK (qty > 0),   -- base
    unit_id     uuid            REFERENCES unit,
    note        text,
    sort_order  integer         NOT NULL DEFAULT 0,
    created_at  timestamptz     NOT NULL DEFAULT now(),
    updated_at  timestamptz     NOT NULL DEFAULT now(),
    FOREIGN KEY (rotation_id, week_count) REFERENCES meal_rotation (id, week_count)
        ON UPDATE CASCADE ON DELETE CASCADE,
    CHECK (week_index >= 0 AND week_index < week_count),
    CHECK (CASE kind
        WHEN 'recipe'  THEN recipe_id IS NOT NULL AND servings IS NOT NULL
                            AND product_id IS NULL AND qty IS NULL AND unit_id IS NULL
        WHEN 'product' THEN product_id IS NOT NULL AND qty IS NOT NULL
                            AND recipe_id IS NULL AND servings IS NULL
        WHEN 'note'    THEN note IS NOT NULL AND recipe_id IS NULL AND servings IS NULL
                            AND product_id IS NULL AND qty IS NULL AND unit_id IS NULL
    END)
);
CREATE INDEX ON meal_rotation_entry (rotation_id, week_index, weekday);
CREATE INDEX ON meal_rotation_entry (slot_id);
CREATE INDEX ON meal_rotation_entry (recipe_id);
CREATE INDEX ON meal_rotation_entry (product_id);

-- Alteração pontual de uma refeição numa data. Sem entradas = refeição saltada.
CREATE TABLE meal_override (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    on_date    date        NOT NULL,
    slot_id    uuid        NOT NULL REFERENCES meal_slot,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (on_date, slot_id)
);
CREATE INDEX ON meal_override (slot_id);

CREATE TABLE meal_override_entry (
    id          uuid            PRIMARY KEY DEFAULT uuidv7(),
    override_id uuid            NOT NULL REFERENCES meal_override ON DELETE CASCADE,
    kind        meal_entry_kind NOT NULL,
    recipe_id   uuid            REFERENCES recipe,
    servings    numeric(6,2)    CHECK (servings > 0),
    product_id  uuid            REFERENCES product,
    qty         numeric(14,3)   CHECK (qty > 0),   -- base
    unit_id     uuid            REFERENCES unit,
    note        text,
    sort_order  integer         NOT NULL DEFAULT 0,
    created_at  timestamptz     NOT NULL DEFAULT now(),
    updated_at  timestamptz     NOT NULL DEFAULT now(),
    CHECK (CASE kind
        WHEN 'recipe'  THEN recipe_id IS NOT NULL AND servings IS NOT NULL
                            AND product_id IS NULL AND qty IS NULL AND unit_id IS NULL
        WHEN 'product' THEN product_id IS NOT NULL AND qty IS NOT NULL
                            AND recipe_id IS NULL AND servings IS NULL
        WHEN 'note'    THEN note IS NOT NULL AND recipe_id IS NULL AND servings IS NULL
                            AND product_id IS NULL AND qty IS NULL AND unit_id IS NULL
    END)
);
CREATE INDEX ON meal_override_entry (override_id);
CREATE INDEX ON meal_override_entry (recipe_id);
CREATE INDEX ON meal_override_entry (product_id);

-- ═══════════════════════════ Triggers ═══════════════════════════

-- Tabelas copiadas para o telemóvel.
CALL sync_enable('app_user');
CALL sync_enable('unit');
CALL sync_enable('category');
CALL sync_enable('location');
CALL sync_enable('store');
CALL sync_enable('product');
CALL sync_enable('product_unit');
CALL sync_enable('product_barcode');
CALL sync_enable('stock_lot');
CALL sync_enable('shopping_list');
CALL sync_enable('shopping_list_item');

-- Tabelas só online.
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON recipe
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON recipe_ingredient
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON meal_slot
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON meal_rotation
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON meal_rotation_entry
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON meal_override
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER touch_updated_at BEFORE UPDATE ON meal_override_entry
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
