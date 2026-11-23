ALTER TABLE agendamento ADD COLUMN versao BIGINT NOT NULL DEFAULT 0;
ALTER TABLE agendamento ADD COLUMN concluido_por_id BIGINT REFERENCES usuario(id);
ALTER TABLE agendamento ADD COLUMN concluido_em TIMESTAMPTZ;
ALTER TABLE agendamento ADD CONSTRAINT ck_conclusao_auditoria CHECK ((concluido_por_id IS NULL) = (concluido_em IS NULL));
