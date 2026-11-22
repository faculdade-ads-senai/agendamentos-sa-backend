package com.agendaSa.usuarios.dto;
import jakarta.validation.constraints.*;
import com.fasterxml.jackson.annotation.JsonAnySetter;

public class AtualizarMeuUsuarioRequest {
    @NotBlank @Size(max=120) private String nome;
    private String telefone;
    private String endereco;
    private boolean telefoneInformado;
    private boolean enderecoInformado;
    public AtualizarMeuUsuarioRequest() {}
    public AtualizarMeuUsuarioRequest(String nome) { setNome(nome); }
    public String nome() { return nome; }
    public void setNome(String value) { nome = value == null ? null : value.strip(); }
    public String telefone() { return telefone; }
    public String endereco() { return endereco; }
    public boolean telefoneInformado() { return telefoneInformado; }
    public boolean enderecoInformado() { return enderecoInformado; }
    public void setTelefone(String value) { telefoneInformado = true; telefone = value; }
    public void setEndereco(String value) { enderecoInformado = true; endereco = value; }
    @JsonAnySetter public void rejeitarCampo(String name, Object ignored) {
        throw new IllegalArgumentException("Campo nao permitido no cadastro proprio.");
    }
    @Override public String toString() { return "AtualizarMeuUsuarioRequest[protegido]"; }
}
