package com.agendaSa.convites.dto;

import com.agendaSa.convites.model.ConviteUsuario;
import com.agendaSa.shared.dto.HistoricoAcao;
import java.time.OffsetDateTime;
import java.util.*;

public record ConviteResponse(Long id, long usuarioId, long administradorId, OffsetDateTime criadoEm,
                              OffsetDateTime expiraEm, String status, String link, List<HistoricoAcao> historico) {
    public static ConviteResponse from(ConviteUsuario c, String link, Map<Long, String> nomes) {
        String status = c.isRevogado() ? "REVOGADO" : c.getUtilizadoEm() != null ? "UTILIZADO"
                : c.getExpiraEm().isAfter(OffsetDateTime.now()) ? "PENDENTE" : "EXPIRADO";
        var historico = new ArrayList<HistoricoAcao>();
        historico.add(new HistoricoAcao("CONVITE_EMITIDO", HistoricoAcao.responsavel(c.getAdministradorId(), nomes.get(c.getAdministradorId())), c.getCriadoEm()));
        if (c.getUtilizadoEm() != null) historico.add(new HistoricoAcao("CONVITE_UTILIZADO", HistoricoAcao.responsavel(c.getUsuarioId(), nomes.get(c.getUsuarioId())), c.getUtilizadoEm()));
        if (c.isRevogado()) historico.add(new HistoricoAcao("CONVITE_REVOGADO", HistoricoAcao.responsavel(c.getRevogadoPorId(), nomes.get(c.getRevogadoPorId())), c.getRevogadoEm()));
        return new ConviteResponse(c.getId(), c.getUsuarioId(), c.getAdministradorId(), c.getCriadoEm(), c.getExpiraEm(), status, link, historico);
    }
}
