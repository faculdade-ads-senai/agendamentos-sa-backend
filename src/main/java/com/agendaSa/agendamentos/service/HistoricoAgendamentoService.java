package com.agendaSa.agendamentos.service;

import com.agendaSa.shared.dto.HistoricoAcao;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.*;

@Service
public class HistoricoAgendamentoService {
    private final JdbcTemplate jdbc;

    public HistoricoAgendamentoService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Recebe somente IDs já autorizados pelo serviço de consultas; uma consulta SQL por página.
    public Map<Long, List<HistoricoAcao>> consultar(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        String parametros = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = """
WITH autorizadas AS (SELECT * FROM agendamento WHERE id IN (%s)), acoes AS (
 SELECT a.id AS consulta_id,'AGENDAMENTO' AS acao,a.criado_por_id AS responsavel_id,a.criado_em AS ocorrido_em,0 AS ordem,0::bigint AS evento_id FROM autorizadas a
 UNION ALL
 SELECT e.referencia_id,'REAGENDAMENTO',e.ator_id,e.criado_em,1,e.id FROM outbox_evento e JOIN autorizadas a ON a.id=e.referencia_id WHERE e.tipo='CONSULTA_REAGENDADA'
 UNION ALL
 SELECT a.id,'CANCELAMENTO',a.cancelado_por_id,a.cancelado_em,2,0 FROM autorizadas a WHERE a.status='CANCELADA'
 UNION ALL
 SELECT a.id,'CONCLUSAO',a.concluido_por_id,a.concluido_em,3,0 FROM autorizadas a WHERE a.status='CONCLUIDA'
)
SELECT h.consulta_id,h.acao,h.responsavel_id,u.nome,h.ocorrido_em FROM acoes h LEFT JOIN usuario u ON u.id=h.responsavel_id
ORDER BY h.consulta_id,h.ordem,h.evento_id
""".formatted(parametros);
        Map<Long, List<HistoricoAcao>> resultado = new HashMap<>();
        jdbc.query(sql, row -> {
            var acao = new HistoricoAcao(
                    row.getString("acao"),
                    HistoricoAcao.responsavel(row.getObject("responsavel_id", Long.class), row.getString("nome")),
                    row.getObject("ocorrido_em", OffsetDateTime.class));
            resultado.computeIfAbsent(row.getLong("consulta_id"), key -> new ArrayList<>()).add(acao);
        }, ids.toArray());
        return resultado;
    }
}
