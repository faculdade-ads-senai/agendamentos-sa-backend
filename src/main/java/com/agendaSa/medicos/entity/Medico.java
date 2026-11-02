package com.agendaSa.medicos.entity;

import jakarta.persistence.*;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

@Entity
@Table(name = "medico")
public class Medico {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 20)
    private String crm;

    @Column(name = "uf_crm", nullable = false, columnDefinition = "char(2)")
    private String ufCrm;

    @Column(nullable = false, length = 100)
    private String especialidade;

    @Column(nullable = false)
    private boolean ativo = true;

    @Generated(event = EventType.INSERT)
    @Column(name = "criado_em", insertable = false, updatable = false, nullable = false)
    private OffsetDateTime criadoEm;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "atualizado_em", insertable = false, updatable = false, nullable = false)
    private OffsetDateTime atualizadoEm;

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String v) {
        nome = v;
    }

    public String getCrm() {
        return crm;
    }

    public void setCrm(String v) {
        crm = v;
    }

    public String getUfCrm() {
        return ufCrm;
    }

    public void setUfCrm(String v) {
        ufCrm = v;
    }

    public String getEspecialidade() {
        return especialidade;
    }

    public void setEspecialidade(String v) {
        especialidade = v;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean v) {
        ativo = v;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public OffsetDateTime getAtualizadoEm() {
        return atualizadoEm;
    }
}
