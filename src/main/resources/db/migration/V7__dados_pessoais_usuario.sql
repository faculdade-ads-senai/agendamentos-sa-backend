ALTER TABLE usuario
    ADD COLUMN cpf_criptografado TEXT,
    ADD COLUMN cpf_indice VARCHAR(64),
    ADD COLUMN nascimento_criptografado TEXT,
    ADD COLUMN telefone_criptografado TEXT,
    ADD COLUMN endereco_criptografado TEXT;

ALTER TABLE usuario ADD CONSTRAINT uk_usuario_cpf_indice UNIQUE (cpf_indice);
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_dados_obrigatorios CHECK (
    (cpf_criptografado IS NULL AND cpf_indice IS NULL AND nascimento_criptografado IS NULL)
    OR (cpf_criptografado IS NOT NULL AND cpf_indice IS NOT NULL AND nascimento_criptografado IS NOT NULL)
);
