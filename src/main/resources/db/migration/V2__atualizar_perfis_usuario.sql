ALTER TABLE usuario DROP CONSTRAINT ck_usuario_perfil;

UPDATE usuario SET perfil = 'ADMINISTRADOR' WHERE perfil = 'ADMIN';

ALTER TABLE usuario ADD CONSTRAINT ck_usuario_perfil
    CHECK (perfil IN ('ADMINISTRADOR', 'PACIENTE', 'MEDICO', 'RECEPCIONISTA'));
