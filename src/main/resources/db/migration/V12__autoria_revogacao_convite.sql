-- Registros antigos permanecem sem autoria/data de revogação; não inferir o administrador.
ALTER TABLE convite_usuario ADD COLUMN revogado_por_id BIGINT REFERENCES usuario(id);
ALTER TABLE convite_usuario ADD COLUMN revogado_em TIMESTAMPTZ;
ALTER TABLE convite_usuario ADD CONSTRAINT ck_revogacao_auditoria
 CHECK (revogado OR (revogado_por_id IS NULL AND revogado_em IS NULL));
