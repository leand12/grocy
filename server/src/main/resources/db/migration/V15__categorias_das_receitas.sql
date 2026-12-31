-- As categorias das receitas (docs/receitas.md, Categorias): uma lista simples, com nome e ordem, como as refeições do
-- dia. Cada receita está numa só, ou em nenhuma, e a lista das receitas mostra uma secção por categoria, por esta ordem.
CREATE TABLE recipe_category (
    id         uuid        PRIMARY KEY DEFAULT uuidv7(),
    name       text        NOT NULL CHECK (btrim(name) <> ''),
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX recipe_category_name_key ON recipe_category (lower(name));

CREATE TRIGGER touch_updated_at BEFORE UPDATE ON recipe_category
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- Apagar uma categoria deixa as receitas dela sem categoria.
ALTER TABLE recipe ADD COLUMN category_id uuid REFERENCES recipe_category ON DELETE SET NULL;
CREATE INDEX recipe_category_id_idx ON recipe (category_id);
