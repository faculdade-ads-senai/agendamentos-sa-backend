package com.agendaSa.usuarios.model;


import com.agendaSa.shared.enums.Perfil;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

@Entity
@Table(name = "usuario")
public class Usuario {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private long id;

    private String nome;

    private String email;

    @Column(name = "google_id", unique = true, length = 255)
    private String googleSub;

    private boolean master;

    @Column(name = "ativado_em")
    private OffsetDateTime ativadoEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Perfil perfil;

    private boolean ativo;

    @com.fasterxml.jackson.annotation.JsonIgnore @Column(name = "cpf_criptografado") private String cpfCriptografado;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(name = "cpf_indice", length = 64) private String cpfIndice;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(name = "nascimento_criptografado") private String nascimentoCriptografado;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(name = "telefone_criptografado") private String telefoneCriptografado;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(name = "endereco_criptografado") private String enderecoCriptografado;

    public String getCpfCriptografado() { return cpfCriptografado; }
    public void setCpfCriptografado(String value) { cpfCriptografado = value; }
    public String getCpfIndice() { return cpfIndice; }
    public void setCpfIndice(String value) { cpfIndice = value; }
    public String getNascimentoCriptografado() { return nascimentoCriptografado; }
    public void setNascimentoCriptografado(String value) { nascimentoCriptografado = value; }
    public String getTelefoneCriptografado() { return telefoneCriptografado; }
    public void setTelefoneCriptografado(String value) { telefoneCriptografado = value; }
    public String getEnderecoCriptografado() { return enderecoCriptografado; }
    public void setEnderecoCriptografado(String value) { enderecoCriptografado = value; }
    public boolean isCadastroCompleto() { return cpfCriptografado != null && cpfIndice != null && nascimentoCriptografado != null; }


    @Generated(event = EventType.INSERT)
    @Column(name = "criado_em", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "atualizado_em", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime atualizadoEm;

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    public OffsetDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public void setAtualizadoEm(OffsetDateTime atualizadoEm) {
        this.atualizadoEm = atualizadoEm;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(OffsetDateTime criadoEm) {
        this.criadoEm = criadoEm;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public Perfil getPerfil() {
        return perfil;
    }

    public void setPerfil(Perfil perfil) {
        this.perfil = perfil;
    }

    public String getGoogleSub() { return googleSub; }
    public void setGoogleSub(String googleSub) { this.googleSub = googleSub; }
    public boolean isMaster() { return master; }
    public void setMaster(boolean master) { this.master = master; }
    public OffsetDateTime getAtivadoEm() { return ativadoEm; }
    public void setAtivadoEm(OffsetDateTime ativadoEm) { this.ativadoEm = ativadoEm; }
    public String getStatusCadastro() { return ativadoEm == null ? "PENDENTE" : "ATIVADO"; }
}
