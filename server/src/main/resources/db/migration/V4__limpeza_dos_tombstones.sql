-- A limpeza apaga os tombstones antigos. purged_version é a versão do mais recente apagado: um
-- telemóvel com o cursor antes dela pode não ter visto um apagamento e tem de descarregar tudo.
-- Ver docs/lista-de-compras.md (Limpezas).

ALTER TABLE sync_state
    ADD COLUMN purged_version bigint NOT NULL DEFAULT 0 CHECK (purged_version >= 0),
    ADD CHECK (purged_version <= version);
