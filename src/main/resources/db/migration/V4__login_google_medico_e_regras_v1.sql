-- Agenda SA - PostgreSQL 16+
-- Migração Flyway V4: decisões do grupo de 17/11/2026 (DEC-02 e DEC-03).
--
-- 1. Login só pelo Google: o usuário guarda o identificador da conta Google
--    (campo "sub" do token) e a senha passa a ser opcional. A senha continua
--    existindo só para o login de teste do perfil dev.
-- 2. Recepcionista é o próprio administrador: o perfil RECEPCIONISTA sai.
-- 3. O médico entra no sistema: cada médico pode ser ligado a um usuário
--    com perfil MEDICO. É opcional no banco por causa dos médicos já
--    cadastrados; a API exige o vínculo no cadastro de médico novo.
-- 4. A consulta dura de 30 a 60 minutos (o médico define em cada janela).
-- 5. Todo cancelamento exige motivo.
--
-- Os UPDATE antes de cada restrição ajustam linhas antigas (bancos de
-- desenvolvimento com dados de demonstração), para a restrição entrar sem erro.

-- 1. Login com Google ---------------------------------------------------------
ALTER TABLE usuario
    ADD COLUMN google_id VARCHAR(255);

ALTER TABLE usuario
    ADD CONSTRAINT uk_usuario_google_id UNIQUE (google_id);

ALTER TABLE usuario
    ADD CONSTRAINT ck_usuario_google_id_nao_vazio CHECK (google_id IS NULL OR btrim(google_id) <> '');

ALTER TABLE usuario
    ALTER COLUMN senha_hash DROP NOT NULL;

-- 2. Perfis: ADMIN, PACIENTE e MEDICO -----------------------------------------
UPDATE usuario SET perfil = 'ADMIN' WHERE perfil = 'RECEPCIONISTA';

ALTER TABLE usuario DROP CONSTRAINT ck_usuario_perfil;

ALTER TABLE usuario ADD CONSTRAINT ck_usuario_perfil
    CHECK (perfil IN ('ADMIN', 'PACIENTE', 'MEDICO'));

-- 3. Médico ligado a um usuário -----------------------------------------------
ALTER TABLE medico
    ADD COLUMN usuario_id BIGINT REFERENCES usuario(id);

ALTER TABLE medico
    ADD CONSTRAINT uk_medico_usuario UNIQUE (usuario_id);

-- 4. Duração da consulta: 30 a 60 minutos --------------------------------------
ALTER TABLE agenda_medico DROP CONSTRAINT ck_agenda_duracao;

UPDATE agenda_medico SET duracao_minutos = 30 WHERE duracao_minutos < 30;
UPDATE agenda_medico SET duracao_minutos = 60 WHERE duracao_minutos > 60;

ALTER TABLE agenda_medico ADD CONSTRAINT ck_agenda_duracao
    CHECK (duracao_minutos BETWEEN 30 AND 60);

-- 5. Motivo obrigatório no cancelamento ----------------------------------------
UPDATE agendamento
   SET motivo_cancelamento = 'Motivo não informado'
 WHERE status = 'CANCELADA'
   AND (motivo_cancelamento IS NULL OR btrim(motivo_cancelamento) = '');

ALTER TABLE agendamento ADD CONSTRAINT ck_agendamento_motivo_cancelamento
    CHECK (status <> 'CANCELADA'
           OR (motivo_cancelamento IS NOT NULL AND btrim(motivo_cancelamento) <> ''));
