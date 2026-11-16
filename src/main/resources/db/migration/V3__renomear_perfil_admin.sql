ALTER TABLE usuario DROP CONSTRAINT ck_usuario_perfil;

UPDATE usuario SET perfil = 'ADMIN' WHERE perfil = 'ADMINISTRADOR';

ALTER TABLE usuario ADD CONSTRAINT ck_usuario_perfil
    CHECK (perfil IN ('ADMIN', 'PACIENTE', 'MEDICO', 'RECEPCIONISTA'));
