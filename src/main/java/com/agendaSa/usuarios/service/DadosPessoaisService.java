package com.agendaSa.usuarios.service;

import com.agendaSa.shared.crypto.DadosCryptoService;
import com.agendaSa.usuarios.dto.*;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import com.agendaSa.usuarios.exception.UsuarioNaoEncontradoException;
import com.agendaSa.usuarios.validation.DadosPessoaisValidator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;

@Service
public class DadosPessoaisService {
    private final UsuarioRepository usuarios;
    private final DadosCryptoService crypto;
    public DadosPessoaisService(UsuarioRepository usuarios, DadosCryptoService crypto) {
        this.usuarios = usuarios; this.crypto = crypto;
    }
    public void aplicar(Usuario usuario, DadosPessoaisRequest input) {
        var dados = DadosPessoaisValidator.validar(input);
        String index = crypto.cpfIndex(dados.cpf());
        if (usuarios.existsByCpfIndiceAndIdNot(index, usuario.getId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "CPF ja cadastrado.");
        usuario.setCpfIndice(index);
        usuario.setCpfCriptografado(crypto.encrypt(usuario.getId(), "cpf", dados.cpf()));
        usuario.setNascimentoCriptografado(crypto.encrypt(usuario.getId(), "nascimento", dados.dataNascimento().toString()));
        contato(usuario, dados.telefone(), dados.endereco(), true, true);
    }
    public void contato(Usuario usuario, String telefone, String endereco, boolean alterarTelefone, boolean alterarEndereco) {
        if (alterarTelefone) usuario.setTelefoneCriptografado(crypto.encrypt(usuario.getId(), "telefone", DadosPessoaisValidator.telefone(telefone)));
        if (alterarEndereco) usuario.setEnderecoCriptografado(crypto.encrypt(usuario.getId(), "endereco", DadosPessoaisValidator.endereco(endereco)));
    }
    @Transactional(readOnly = true)
    public DadosPessoaisResponse consultar(long id) {
        return resposta(usuarios.findById(id).orElseThrow(() -> new UsuarioNaoEncontradoException(id)));
    }
    public DadosPessoaisResponse resposta(Usuario usuario) {
        long id = usuario.getId();
        String nascimento = crypto.decrypt(id, "nascimento", usuario.getNascimentoCriptografado());
        try {
            return new DadosPessoaisResponse(id, usuario.getNome(), usuario.getEmail(),
                    crypto.decrypt(id, "cpf", usuario.getCpfCriptografado()), nascimento == null ? null : LocalDate.parse(nascimento),
                    crypto.decrypt(id, "telefone", usuario.getTelefoneCriptografado()),
                    crypto.decrypt(id, "endereco", usuario.getEnderecoCriptografado()), usuario.isCadastroCompleto());
        } catch (java.time.DateTimeException ex) { throw new com.agendaSa.shared.crypto.DadosProtegidosException(); }
    }
}
