package com.agendaSa.usuarios.service;

import com.agendaSa.auth.service.IdentidadeGoogleService;
import com.agendaSa.usuarios.dto.AtualizarMeuUsuarioRequest;
import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MeuUsuarioService {
    private final UsuarioRepository usuarios;
    private final DadosPessoaisService dados;

    public MeuUsuarioService(UsuarioRepository usuarios, DadosPessoaisService dados) { this.usuarios = usuarios; this.dados = dados; }

    public UsuarioResponse consultar(String googleSub) {
        return UsuarioResponse.from(encontrar(googleSub));
    }

    @Transactional
    public UsuarioResponse atualizar(String googleSub, AtualizarMeuUsuarioRequest request) {
        long id = encontrar(googleSub).getId();
        Usuario usuario = usuarios.lockById(id).orElseThrow(IdentidadeGoogleService::negado);
        if (!usuario.isAtivo() || usuario.getAtivadoEm() == null || !googleSub.equals(usuario.getGoogleSub())) {
            throw IdentidadeGoogleService.negado();
        }
        dados.contato(usuario, request.telefone(), request.endereco(), request.telefoneInformado(), request.enderecoInformado());
        usuario.setNome(request.nome());
        return UsuarioResponse.from(usuarios.saveAndFlush(usuario));
    }

    public com.agendaSa.usuarios.dto.DadosPessoaisResponse dadosPessoais(String sub) { return dados.resposta(encontrar(sub)); }

    private Usuario encontrar(String googleSub) {
        return usuarios.findByGoogleSub(googleSub).filter(u -> u.isAtivo() && u.getAtivadoEm() != null)
                .orElseThrow(IdentidadeGoogleService::negado);
    }
}
