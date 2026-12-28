-- A descongelação deixa de se confirmar (docs/conservacao.md, Operações): a instrução depois de descongelado conta da
-- saída do Congelador. Um lote que estava a descongelar fica por verificar: o prazo projetado calcula-se no servidor,
-- e não aqui.
UPDATE stock_lot SET preservation_issue = 'verify' WHERE preservation_issue = 'thawing';
ALTER TABLE stock_lot
    DROP CONSTRAINT lot_thaw,
    DROP COLUMN thawed_at,
    DROP CONSTRAINT stock_lot_preservation_issue_check,
    ADD CONSTRAINT stock_lot_preservation_issue_check
        CHECK (preservation_issue IN ('storage', 'verify', 'unknown_open', 'expired', 'refreeze'));
