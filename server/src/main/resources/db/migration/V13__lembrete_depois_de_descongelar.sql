-- Sem instrução depois de descongelado, vale o lembrete da casa do Frigorífico, a contar da saída do Congelador
-- (docs/conservacao.md, Operações). Copia-se à entrada, como os outros lembretes; os lotes que já existem ficam sem ele.
ALTER TABLE stock_lot ADD COLUMN thaw_review_days integer CHECK (thaw_review_days >= 0);
