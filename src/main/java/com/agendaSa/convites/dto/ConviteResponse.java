package com.agendaSa.convites.dto;

import com.agendaSa.convites.model.ConviteUsuario;
import java.time.OffsetDateTime;

public record ConviteResponse(Long id, long usuarioId, long administradorId, OffsetDateTime criadoEm,
                              OffsetDateTime expiraEm, String status, String link) {
    public static ConviteResponse from(ConviteUsuario c, String link) {
        String status = c.isRevogado() ? "REVOGADO" : c.getUtilizadoEm() != null ? "UTILIZADO"
                : c.getExpiraEm().isAfter(OffsetDateTime.now()) ? "PENDENTE" : "EXPIRADO";
        return new ConviteResponse(c.getId(), c.getUsuarioId(), c.getAdministradorId(), c.getCriadoEm(), c.getExpiraEm(), status, link);
    }
}