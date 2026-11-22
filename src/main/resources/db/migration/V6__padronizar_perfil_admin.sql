-- Align the public ADMIN contract without changing IDs, identities or related data.
ALTER TABLE usuario DROP CONSTRAINT ck_usuario_master;
ALTER TABLE usuario DROP CONSTRAINT ck_usuario_perfil;
UPDATE usuario SET perfil = 'ADMIN' WHERE perfil = 'ADMINISTRADOR';
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_perfil
    CHECK (perfil IN ('ADMIN', 'MEDICO', 'PACIENTE'));
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_master
    CHECK (NOT master OR (perfil = 'ADMIN' AND ativo));
