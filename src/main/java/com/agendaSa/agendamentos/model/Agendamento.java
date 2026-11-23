package com.agendaSa.agendamentos.model;

import jakarta.persistence.*;

@Entity
@Table(name = "agendamento")
public class Agendamento {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "paciente_id")
    private com.agendaSa.usuarios.model.Usuario paciente;

    @ManyToOne
    @JoinColumn(name = "medico_id")
    private com.agendaSa.medicos.model.Medico medico;

    @ManyToOne
    @JoinColumn(name = "criado_por_id")
    private com.agendaSa.usuarios.model.Usuario criadoPor;

    @ManyToOne
    @JoinColumn(name = "cancelado_por_id")
    private com.agendaSa.usuarios.model.Usuario canceladoPor;

    @ManyToOne
    @JoinColumn(name = "concluido_por_id")
    private com.agendaSa.usuarios.model.Usuario concluidoPor;

    private java.time.OffsetDateTime inicio;
    private java.time.OffsetDateTime fim;

    @Enumerated(EnumType.STRING)
    private StatusAgendamento status = StatusAgendamento.AGENDADA;

    private String motivoCancelamento;
    private java.time.OffsetDateTime canceladoEm;
    private java.time.OffsetDateTime concluidoEm;

    @org.hibernate.annotations.Generated(event = org.hibernate.generator.EventType.INSERT)
    @Column(name = "criado_em", insertable = false, updatable = false)
    private java.time.OffsetDateTime criadoEm;

    @org.hibernate.annotations.Generated(
            event = {
                org.hibernate.generator.EventType.INSERT,
                org.hibernate.generator.EventType.UPDATE
            })
    @Column(name = "atualizado_em", insertable = false, updatable = false)
    private java.time.OffsetDateTime atualizadoEm;

    @Version private long versao;

    public Long getId() {
        return id;
    }

    public void setId(Long v) {
        id = v;
    }

    public com.agendaSa.usuarios.model.Usuario getPaciente() {
        return paciente;
    }

    public void setPaciente(com.agendaSa.usuarios.model.Usuario v) {
        paciente = v;
    }

    public com.agendaSa.medicos.model.Medico getMedico() {
        return medico;
    }

    public void setMedico(com.agendaSa.medicos.model.Medico v) {
        medico = v;
    }

    public com.agendaSa.usuarios.model.Usuario getCriadoPor() {
        return criadoPor;
    }

    public void setCriadoPor(com.agendaSa.usuarios.model.Usuario v) {
        criadoPor = v;
    }

    public com.agendaSa.usuarios.model.Usuario getCanceladoPor() {
        return canceladoPor;
    }

    public void setCanceladoPor(com.agendaSa.usuarios.model.Usuario v) {
        canceladoPor = v;
    }

    public com.agendaSa.usuarios.model.Usuario getConcluidoPor() {
        return concluidoPor;
    }

    public void setConcluidoPor(com.agendaSa.usuarios.model.Usuario v) {
        concluidoPor = v;
    }

    public java.time.OffsetDateTime getInicio() {
        return inicio;
    }

    public void setInicio(java.time.OffsetDateTime v) {
        inicio = v;
    }

    public java.time.OffsetDateTime getFim() {
        return fim;
    }

    public void setFim(java.time.OffsetDateTime v) {
        fim = v;
    }

    public StatusAgendamento getStatus() {
        return status;
    }

    public void setStatus(StatusAgendamento v) {
        status = v;
    }

    public String getMotivoCancelamento() {
        return motivoCancelamento;
    }

    public void setMotivoCancelamento(String v) {
        motivoCancelamento = v;
    }

    public java.time.OffsetDateTime getCanceladoEm() {
        return canceladoEm;
    }

    public void setCanceladoEm(java.time.OffsetDateTime v) {
        canceladoEm = v;
    }

    public java.time.OffsetDateTime getConcluidoEm() {
        return concluidoEm;
    }

    public void setConcluidoEm(java.time.OffsetDateTime v) {
        concluidoEm = v;
    }

    public java.time.OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(java.time.OffsetDateTime v) {
        criadoEm = v;
    }

    public java.time.OffsetDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public void setAtualizadoEm(java.time.OffsetDateTime v) {
        atualizadoEm = v;
    }

    public long getVersao() {
        return versao;
    }

    public void setVersao(long v) {
        versao = v;
    }
}
