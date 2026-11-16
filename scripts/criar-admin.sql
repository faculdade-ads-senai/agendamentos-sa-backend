-- Execute manualmente no pgAdmin, no banco da aplicação, após aplicar a V3.
-- Substitua nome, e-mail e senha antes de executar.
-- Senha: de 8 a 72 caracteres, no máximo 72 bytes UTF-8.
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO usuario (nome, email, senha_hash, perfil, ativo)
VALUES (
    'Administrador',
    lower(trim('admin@exemplo.com')),
    crypt('SUBSTITUA_PELA_SUA_SENHA', gen_salt('bf', 10)),
    'ADMIN',
    true
)
RETURNING id, nome, email, perfil, ativo;
