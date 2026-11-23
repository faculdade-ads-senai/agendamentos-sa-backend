-- Identidade de novos médicos pertence ao usuário. Preserva nomes de legados sem vínculo.
ALTER TABLE medico ALTER COLUMN nome DROP NOT NULL;
ALTER TABLE medico ADD CONSTRAINT ck_medico_identidade
    CHECK (usuario_id IS NOT NULL OR nome IS NOT NULL);
