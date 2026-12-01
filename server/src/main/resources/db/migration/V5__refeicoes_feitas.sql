-- Refeições feitas (docs/plano.md): cozinhar para uma refeição do plano liga o batch a ela, e a refeição
-- fica feita enquanto o batch não for desfeito.

ALTER TABLE stock_batch
    ADD COLUMN meal_date    date,
    -- Uma refeição do dia apagada deixa o batch, já sem refeição; a data fica.
    ADD COLUMN meal_slot_id uuid REFERENCES meal_slot ON DELETE SET NULL,
    ADD CONSTRAINT stock_batch_meal_needs_date CHECK (meal_slot_id IS NULL OR meal_date IS NOT NULL);

-- Uma só vez por refeição: quem cozinha outra vez cozinha sem a refeição.
CREATE UNIQUE INDEX stock_batch_meal_done ON stock_batch (meal_date, meal_slot_id)
    WHERE meal_slot_id IS NOT NULL AND undone_at IS NULL;
