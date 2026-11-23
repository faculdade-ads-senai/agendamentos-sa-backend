CREATE TABLE google_agenda_conexao (
 usuario_id BIGINT PRIMARY KEY REFERENCES usuario(id), conectado BOOLEAN NOT NULL DEFAULT FALSE,
 requer_reconexao BOOLEAN NOT NULL DEFAULT FALSE, refresh_criptografado TEXT,
 geracao BIGINT NOT NULL DEFAULT 0, autorizado_em TIMESTAMPTZ, desconectado_em TIMESTAMPTZ,
 ultima_falha VARCHAR(80), cliente_id VARCHAR(255), google_sub VARCHAR(255),
 CHECK(NOT conectado OR refresh_criptografado IS NOT NULL)
);
CREATE TABLE google_agenda_evento (
 agendamento_id BIGINT PRIMARY KEY REFERENCES agendamento(id), usuario_id BIGINT NOT NULL REFERENCES usuario(id),
 evento_google_id VARCHAR(128) NOT NULL UNIQUE, calendario VARCHAR(20) NOT NULL DEFAULT 'primary' CHECK(calendario='primary'),
 estado VARCHAR(30) NOT NULL DEFAULT 'PENDENTE', ultima_versao BIGINT NOT NULL DEFAULT -1,
 sincronizado_em TIMESTAMPTZ, tentativas INTEGER NOT NULL DEFAULT 0, ultimo_erro VARCHAR(80)
);
CREATE INDEX ix_google_evento_usuario ON google_agenda_evento(usuario_id);
