-- Os perfis de conservação, o rótulo e os lembretes dos lotes (docs/conservacao.md).
-- Só o esquema: ainda não há dados reais, por isso os lotes que já existam não se convertem.

-- As chaves estáveis dos perfis do módulo shared. NULL mantém o catálogo antigo
-- e permite que uma variedade ou uma embalagem siga o alimento.
CREATE DOMAIN preservation_profile_key AS text CHECK (
    VALUE IN ('pantry', 'quiet', 'whole', 'produce', 'chilled', 'after_open', 'counter', 'frozen', 'prepared', 'manual')
);

-- A categoria apenas sugere um perfil ao criar o alimento de raiz.
ALTER TABLE category ADD COLUMN profile_key preservation_profile_key;

-- Os valores recomendados vivem em BasicFood, no módulo shared. As escolhas da casa continuam em due_rule.
ALTER TABLE product
    ADD COLUMN profile_key preservation_profile_key,
    ADD COLUMN basic_key text CHECK (basic_key IN (
        'lemon', 'apple', 'banana', 'orange', 'tomato', 'potato',
        'onion', 'garlic', 'carrot', 'lettuce', 'parsley', 'coriander',
        'mushrooms', 'bread', 'sliced_bread', 'minced_meat', 'salt_cod', 'ham',
        'eggs', 'yogurt', 'butter', 'milk', 'cream', 'rice',
        'pasta', 'flour', 'chickpeas', 'beans', 'olive_oil', 'oil',
        'vinegar', 'salt', 'pepper', 'bay_leaf', 'paprika', 'sugar',
        'water', 'coffee'
    ));

-- A embalagem pode ter outro perfil e instruções do fabricante. A data
-- impressa varia entre lotes. Num conjunto de latas abre-se uma de cada vez.
ALTER TABLE product_barcode
    ADD COLUMN profile_key      preservation_profile_key,
    ADD COLUMN after_open_hours integer CHECK (after_open_hours > 0),
    ADD COLUMN after_thaw_hours integer CHECK (after_thaw_hours > 0),
    ADD COLUMN opening_qty      numeric(14,3),
    ADD CONSTRAINT barcode_whole_opening_units CHECK (
        opening_qty IS NULL OR
        (pack_qty IS NOT NULL AND opening_qty > 0 AND pack_qty % NULLIF(opening_qty, 0) = 0)
    );

-- Os prazos do rótulo, os lembretes da casa e o resultado a ordenar (due_date)
-- têm significados distintos. Uma data enviada sem origem fica em legacy_on.
ALTER TABLE stock_lot
    ADD COLUMN label_date date,
    ADD COLUMN label_kind due_kind,
    ADD COLUMN label_precision text CHECK (label_precision IN ('day', 'month', 'year')),
    ADD COLUMN label_active boolean NOT NULL DEFAULT true,
    ADD COLUMN legacy_on date,
    ADD COLUMN review_on date,
    ADD COLUMN date_skipped boolean NOT NULL DEFAULT false,
    ADD COLUMN due_reason text CHECK (due_reason IN ('use_by', 'best_before', 'unknown', 'review', 'open', 'thaw', 'frozen', 'legacy')),
    ADD COLUMN opened_at timestamptz,
    ADD COLUMN opening_unknown boolean NOT NULL DEFAULT false,
    ADD COLUMN frozen_at timestamptz,
    ADD COLUMN thaw_started_at timestamptz,
    ADD COLUMN thawed_at timestamptz,
    ADD COLUMN instruction_until timestamptz,
    ADD COLUMN preservation_issue text CHECK (preservation_issue IN ('storage', 'verify', 'unknown_open', 'thawing', 'expired', 'refreeze')),
    -- Cópia das indicações à entrada. Alterar o catálogo não altera o lote.
    ADD COLUMN profile_key preservation_profile_key,
    ADD COLUMN required_storage storage_kind,
    ADD COLUMN open_storage storage_kind,
    ADD COLUMN open_location_id uuid REFERENCES location ON DELETE SET NULL,
    ADD COLUMN after_open_hours integer CHECK (after_open_hours > 0),
    ADD COLUMN after_thaw_hours integer CHECK (after_thaw_hours > 0),
    ADD COLUMN opening_qty numeric(14,3) CHECK (opening_qty > 0),
    ADD COLUMN purchase_review_days integer CHECK (purchase_review_days >= 0),
    ADD COLUMN open_review_days integer CHECK (open_review_days >= 0),
    ADD COLUMN freeze_review_days integer CHECK (freeze_review_days >= 0),
    -- Guardada na entrada, para não mudar lotes que já existam ou que já se separaram.
    ADD COLUMN priority_open_review boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT lot_label CHECK (
        (label_date IS NULL AND label_kind IS NULL AND label_precision IS NULL)
        OR (label_date IS NOT NULL AND label_precision IS NOT NULL
            AND (label_precision = 'day' OR label_kind IS NOT DISTINCT FROM 'best_before'::due_kind))
    ),
    ADD CONSTRAINT lot_opened CHECK (
        (opened_at IS NULL OR opened_on IS NOT NULL) AND (NOT opening_unknown OR opened_on IS NULL)
    ),
    ADD CONSTRAINT lot_thaw CHECK (thawed_at IS NULL OR (thaw_started_at IS NOT NULL AND thawed_at >= thaw_started_at));
