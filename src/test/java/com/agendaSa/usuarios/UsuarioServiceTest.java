package com.agendaSa.usuarios;

import com.agendaSa.auth.IdentidadeGoogleServiceTest;
import com.agendaSa.convites.repository.ConviteRepository;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.dto.*;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import com.agendaSa.usuarios.service.UsuarioService;
import org.junit.jupiter.api.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class UsuarioServiceTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void masterNaoPodeSerDesativadoOuTerPerfilAlterado() {
        var repository = mock(UsuarioRepository.class);
        var usuario = new Usuario(); usuario.setMaster(true); usuario.setAtivo(true); usuario.setPerfil(Perfil.ADMIN); usuario.setEmail("master@gmail.com");
        when(repository.lockById(1)).thenReturn(Optional.of(usuario));
        var service = new UsuarioService(repository, mock(ConviteRepository.class), mock(com.agendaSa.usuarios.service.DadosPessoaisService.class));
        assertThatThrownBy(() -> service.desativar(1)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> service.atualizar(1, new AtualizarUsuarioRequest("Master", "master@gmail.com", Perfil.PACIENTE, true)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void administradorNaoAlteraProprioPerfil() {
        var repository = mock(UsuarioRepository.class);
        var usuario = new Usuario(); usuario.setGoogleSub("sub"); usuario.setPerfil(Perfil.ADMIN);
        when(repository.lockById(1)).thenReturn(Optional.of(usuario));
        var principal = IdentidadeGoogleServiceTest.google("sub", "admin@gmail.com", true);
        SecurityContextHolder.getContext().setAuthentication(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google"));
        var service = new UsuarioService(repository, mock(ConviteRepository.class), mock(com.agendaSa.usuarios.service.DadosPessoaisService.class));
        assertThatThrownBy(() -> service.atualizar(1, new AtualizarUsuarioRequest("Admin", "admin@gmail.com", Perfil.MEDICO, true)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
}