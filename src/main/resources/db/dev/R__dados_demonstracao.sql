-- Agenda SA - dados fictícios para desenvolvimento e demonstração.
--
-- Só roda com o perfil dev (application-dev.yaml inclui classpath:db/dev).
-- Pode rodar de novo sem duplicar: cada inserção confere se o registro já existe.
-- Senha de todos os usuários de demonstração: Demo@1234 (hash BCrypt abaixo).
-- A senha só serve para o login de teste do perfil dev; fora dele o login é pelo Google
-- (V4). Os e-mails são fictícios (example.com) e não têm conta Google.
-- As datas são relativas à semana em que o script roda, no fuso America/Sao_Paulo:
-- há consultas futuras (próxima semana) e passadas (semana anterior).

-- Usuários ------------------------------------------------------------------
INSERT INTO usuario (nome, email, senha_hash, perfil)
VALUES
    ('Administrador Demo', 'admin.demo@example.com',
     '$2a$10$cvouiovzipbsB8DmGTKlHergSEhzAiMke9Q2cUhfKsEleAYntncuK', 'ADMIN'),
    ('Ana Paciente', 'ana.demo@example.com',
     '$2a$10$cvouiovzipbsB8DmGTKlHergSEhzAiMke9Q2cUhfKsEleAYntncuK', 'PACIENTE'),
    ('Bruno Paciente', 'bruno.demo@example.com',
     '$2a$10$cvouiovzipbsB8DmGTKlHergSEhzAiMke9Q2cUhfKsEleAYntncuK', 'PACIENTE'),
    ('Dra. Carla Souza', 'carla.demo@example.com',
     '$2a$10$cvouiovzipbsB8DmGTKlHergSEhzAiMke9Q2cUhfKsEleAYntncuK', 'MEDICO'),
    ('Dr. Diego Lima', 'diego.demo@example.com',
     '$2a$10$cvouiovzipbsB8DmGTKlHergSEhzAiMke9Q2cUhfKsEleAYntncuK', 'MEDICO'),
    ('Dra. Elisa Rocha', 'elisa.demo@example.com',
     '$2a$10$cvouiovzipbsB8DmGTKlHergSEhzAiMke9Q2cUhfKsEleAYntncuK', 'MEDICO')
ON CONFLICT ((lower(email))) DO NOTHING;

-- Médicos -------------------------------------------------------------------
INSERT INTO medico (nome, crm, uf_crm, especialidade)
VALUES
    ('Dra. Carla Souza', 'DEMO-1001', 'SC', 'Clínica geral'),
    ('Dr. Diego Lima', 'DEMO-1002', 'SC', 'Cardiologia'),
    ('Dra. Elisa Rocha', 'DEMO-1003', 'SC', 'Dermatologia')
ON CONFLICT ON CONSTRAINT uk_medico_crm_uf DO NOTHING;

-- Cada médico de demonstração entra com o próprio usuário (perfil MEDICO, V4).
UPDATE medico m
   SET usuario_id = u.id
  FROM (VALUES ('DEMO-1001', 'carla.demo@example.com'),
               ('DEMO-1002', 'diego.demo@example.com'),
               ('DEMO-1003', 'elisa.demo@example.com')) AS v (crm, email)
  JOIN usuario u ON lower(u.email) = v.email
 WHERE m.crm = v.crm AND m.uf_crm = 'SC' AND m.usuario_id IS NULL;

-- Agenda semanal (1 = segunda ... 7 = domingo) ------------------------------
INSERT INTO agenda_medico (medico_id, dia_semana, hora_inicio, hora_fim, duracao_minutos)
SELECT m.id, j.dia_semana, j.hora_inicio, j.hora_fim, j.duracao_minutos
FROM (VALUES
        ('DEMO-1001', 1, TIME '08:00', TIME '12:00', 30),
        ('DEMO-1001', 1, TIME '13:30', TIME '17:30', 30),
        ('DEMO-1001', 2, TIME '08:00', TIME '12:00', 30),
        ('DEMO-1001', 3, TIME '08:00', TIME '12:00', 30),
        ('DEMO-1001', 4, TIME '08:00', TIME '12:00', 30),
        ('DEMO-1001', 5, TIME '08:00', TIME '12:00', 30),
        ('DEMO-1002', 2, TIME '08:00', TIME '12:00', 40),
        ('DEMO-1002', 4, TIME '08:00', TIME '12:00', 40),
        ('DEMO-1003', 1, TIME '14:00', TIME '18:00', 30),
        ('DEMO-1003', 3, TIME '14:00', TIME '18:00', 30),
        ('DEMO-1003', 5, TIME '14:00', TIME '18:00', 30)
     ) AS j (crm, dia_semana, hora_inicio, hora_fim, duracao_minutos)
JOIN medico m ON m.crm = j.crm AND m.uf_crm = 'SC'
ON CONFLICT ON CONSTRAINT uk_agenda_janela DO NOTHING;

-- Bloqueio: reunião na quarta-feira da próxima semana -------------------------
INSERT INTO bloqueio_agenda (medico_id, inicio, fim, motivo)
SELECT m.id, b.inicio, b.fim, 'Reunião clínica'
FROM medico m
CROSS JOIN LATERAL (
    SELECT (date_trunc('week', current_date::timestamp) + INTERVAL '9 days 8 hours')
               AT TIME ZONE 'America/Sao_Paulo' AS inicio,
           (date_trunc('week', current_date::timestamp) + INTERVAL '9 days 10 hours')
               AT TIME ZONE 'America/Sao_Paulo' AS fim
) b
WHERE m.crm = 'DEMO-1001' AND m.uf_crm = 'SC'
  AND NOT EXISTS (
      SELECT 1 FROM bloqueio_agenda x
      WHERE x.medico_id = m.id AND x.motivo = 'Reunião clínica' AND x.inicio = b.inicio);

-- Agendamentos ----------------------------------------------------------------
-- Horários alinhados às janelas acima: próxima semana (futuros) e semana anterior (passados).
WITH dados (email, crm, dias, hora, minutos, status, motivo) AS (
    VALUES
        ('ana.demo@example.com',   'DEMO-1001',  7, TIME '09:00', 30, 'AGENDADA',  NULL),
        ('bruno.demo@example.com', 'DEMO-1002',  8, TIME '08:40', 40, 'AGENDADA',  NULL),
        ('ana.demo@example.com',   'DEMO-1003', -7, TIME '14:00', 30, 'CONCLUIDA', NULL),
        ('bruno.demo@example.com', 'DEMO-1001', -6, TIME '10:00', 30, 'CANCELADA', 'Imprevisto no trabalho')
),
resolvidos AS (
    SELECT u.id AS paciente_id,
           m.id AS medico_id,
           (date_trunc('week', current_date::timestamp) + d.dias * INTERVAL '1 day'
                + (d.hora - TIME '00:00'))
               AT TIME ZONE 'America/Sao_Paulo' AS inicio,
           d.minutos,
           d.status,
           d.motivo
    FROM dados d
    JOIN usuario u ON lower(u.email) = d.email
    JOIN medico m ON m.crm = d.crm AND m.uf_crm = 'SC'
)
INSERT INTO agendamento (paciente_id, medico_id, criado_por_id, cancelado_por_id, inicio, fim,
                         status, motivo_cancelamento, cancelado_em, criado_em)
SELECT r.paciente_id,
       r.medico_id,
       r.paciente_id,
       CASE WHEN r.status = 'CANCELADA' THEN r.paciente_id END,
       r.inicio,
       r.inicio + r.minutos * INTERVAL '1 minute',
       r.status,
       r.motivo,
       CASE WHEN r.status = 'CANCELADA' THEN r.inicio - INTERVAL '2 days' END,
       LEAST(CURRENT_TIMESTAMP, r.inicio - INTERVAL '7 days')
FROM resolvidos r
WHERE NOT EXISTS (
    SELECT 1 FROM agendamento a
    WHERE (a.medico_id = r.medico_id OR a.paciente_id = r.paciente_id)
      AND tstzrange(a.inicio, a.fim, '[)')
          && tstzrange(r.inicio, r.inicio + r.minutos * INTERVAL '1 minute', '[)'));

-- Notificações dos agendamentos de demonstração --------------------------------
WITH alvo AS (
    SELECT a.id AS agendamento_id,
           a.paciente_id,
           a.status,
           a.inicio,
           a.criado_em,
           a.cancelado_em,
           m.nome AS medico,
           to_char(a.inicio AT TIME ZONE 'America/Sao_Paulo', 'DD/MM "às" HH24:MI') AS quando
    FROM agendamento a
    JOIN medico m ON m.id = a.medico_id
    JOIN usuario u ON u.id = a.paciente_id
    WHERE lower(u.email) IN ('ana.demo@example.com', 'bruno.demo@example.com')
      AND m.crm LIKE 'DEMO-%'
),
novas (agendamento_id, paciente_id, tipo, status, mensagem, enviada_em) AS (
    SELECT agendamento_id, paciente_id, 'CONFIRMACAO', 'ENVIADA',
           'Consulta confirmada com ' || medico || ' em ' || quando || '.', criado_em
    FROM alvo
    UNION ALL
    SELECT agendamento_id, paciente_id, 'LEMBRETE',
           CASE WHEN status = 'AGENDADA' THEN 'PENDENTE' ELSE 'ENVIADA' END,
           'Lembrete: consulta com ' || medico || ' em ' || quando || '.',
           CASE WHEN status = 'AGENDADA' THEN NULL ELSE inicio - INTERVAL '1 day' END
    FROM alvo
    WHERE status IN ('AGENDADA', 'CONCLUIDA')
    UNION ALL
    SELECT agendamento_id, paciente_id, 'CANCELAMENTO', 'ENVIADA',
           'Sua consulta com ' || medico || ' em ' || quando || ' foi cancelada.', cancelado_em
    FROM alvo
    WHERE status = 'CANCELADA'
)
INSERT INTO notificacao (usuario_id, agendamento_id, tipo, canal, status, mensagem, tentativas,
                         criada_em, enviada_em)
SELECT n.paciente_id,
       n.agendamento_id,
       n.tipo,
       'SISTEMA',
       n.status,
       n.mensagem,
       CASE WHEN n.status = 'ENVIADA' THEN 1 ELSE 0 END,
       COALESCE(n.enviada_em, CURRENT_TIMESTAMP),
       n.enviada_em
FROM novas n
WHERE NOT EXISTS (
    SELECT 1 FROM notificacao x
    WHERE x.agendamento_id = n.agendamento_id AND x.tipo = n.tipo);
