package com.agendaSa.convites.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "convite_usuario")
public class ConviteUsuario {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "usuario_id", nullable = false)
    private long usuarioId;
    @Column(name = "administrador_id", nullable = false)
    private long administradorId;
    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    private String tokenHash;
    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;
    @Column(name = "expira_em", nullable = false)
    private OffsetDateTime expiraEm;
    @Column(name = "utilizado_em")
    private OffsetDateTime utilizadoEm;
    private boolean revogado;
    @Column(name = "revogado_por_id")
    private Long revogadoPorId;
    @Column(name = "revogado_em")
    private OffsetDateTime revogadoEm;

    protected ConviteUsuario() {}
    public ConviteUsuario(long usuarioId, long administradorId, String tokenHash, OffsetDateTime agora, OffsetDateTime expiraEm) {
        this.usuarioId = usuarioId;
        this.administradorId = administradorId;
        this.tokenHash = tokenHash;
        this.criadoEm = agora;
        this.expiraEm = expiraEm;
    }
    public Long getId() { return id; }
    public long getUsuarioId() { return usuarioId; }
    public long getAdministradorId() { return administradorId; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
    public OffsetDateTime getExpiraEm() { return expiraEm; }
    public OffsetDateTime getUtilizadoEm() { return utilizadoEm; }
    public boolean isRevogado() { return revogado; }
    public Long getRevogadoPorId() { return revogadoPorId; }
    public OffsetDateTime getRevogadoEm() { return revogadoEm; }
    public boolean valido(OffsetDateTime agora) { return !revogado && utilizadoEm == null && expiraEm.isAfter(agora); }
    public void revogar() { revogado = true; }
    public void revogar(Long responsavelId, OffsetDateTime agora) {
        if (revogado) return;
        revogado = true;
        revogadoPorId = responsavelId;
        revogadoEm = agora;
    }
    public void utilizar(OffsetDateTime agora) { utilizadoEm = agora; }
}
