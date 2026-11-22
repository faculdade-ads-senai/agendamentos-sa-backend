package com.agendaSa.auth;

import com.agendaSa.auth.service.IdentidadeGoogleService;
import com.agendaSa.convites.model.ConviteUsuario;
import com.agendaSa.convites.repository.ConviteRepository;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.*;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

public class IdentidadeGoogleServiceTest {
    UsuarioRepository usuarios;
    ConviteRepository convites;
    IdentidadeGoogleService service;
    Usuario usuario;
    @BeforeEach void setup() {
        usuarios = mock(UsuarioRepository.class);
        convites = mock(ConviteRepository.class);
        service = new IdentidadeGoogleService(usuarios, convites);
        usuario = new Usuario(); usuario.setId(7); usuario.setEmail("pessoa@gmail.com");
        usuario.setAtivo(true); usuario.setPerfil(Perfil.PACIENTE);
        when(usuarios.lockById(7)).thenReturn(Optional.of(usuario));
    }
    public static OidcUser google(String sub, String email, boolean verified) {
        var token = OidcIdToken.withTokenValue("token-apenas-de-teste").subject(sub)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300))
                .claim("email", email).claim("email_verified", verified).build();
        return new DefaultOidcUser(List.of(), token);
    }
    @Test void loginAtivoPorSubIndependeDeMudancaDeEmail() {
        usuario.setGoogleSub("sub"); usuario.setAtivadoEm(OffsetDateTime.now());
        when(usuarios.findByGoogleSub("sub")).thenReturn(Optional.of(usuario));
        assertThat(service.autenticar(google("sub", "novo@gmail.com", true), null)).isSameAs(usuario);
    }
    @Test void desconhecidoNaoEhCadastradoAutomaticamente() {
        assertThatThrownBy(() -> service.autenticar(google("sub", "pessoa@gmail.com", true), null)).isInstanceOf(OAuth2AuthenticationException.class);
        verify(usuarios, never()).save(any());
    }
    @Test void bloqueadoNaoEntra() {
        usuario.setAtivo(false); usuario.setAtivadoEm(OffsetDateTime.now());
        when(usuarios.findByGoogleSub("sub")).thenReturn(Optional.of(usuario));
        assertThatThrownBy(() -> service.autenticar(google("sub", "pessoa@gmail.com", true), null)).isInstanceOf(OAuth2AuthenticationException.class);
    }
    @Test void masterVinculaNoPrimeiroAcesso() {
        usuario.setMaster(true); usuario.setPerfil(Perfil.ADMIN);
        when(usuarios.findByEmailIgnoreCase("pessoa@gmail.com")).thenReturn(Optional.of(usuario));
        service.autenticar(google("sub", "pessoa@gmail.com", true), null);
        assertThat(usuario.getGoogleSub()).isEqualTo("sub");
        assertThat(usuario.getAtivadoEm()).isNotNull();
    }
    @Test void emailSemVerificacaoNaoVinculaMaster() {
        usuario.setMaster(true);
        assertThatThrownBy(() -> service.autenticar(google("sub", "pessoa@gmail.com", false), null)).isInstanceOf(OAuth2AuthenticationException.class);
        assertThat(usuario.getGoogleSub()).isNull();
    }
    @Test void usuarioComumNaoVinculaApenasPorEmail() {
        when(usuarios.findByEmailIgnoreCase("pessoa@gmail.com")).thenReturn(Optional.of(usuario));
        assertThatThrownBy(() -> service.autenticar(google("sub", "pessoa@gmail.com", true), null)).isInstanceOf(OAuth2AuthenticationException.class);
    }
    private ConviteUsuario convite() {
        var convite = new ConviteUsuario(7, 1, "hash", OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusHours(1));
        when(convites.usuarioDoToken("hash")).thenReturn(Optional.of(7L));
        when(convites.findByTokenHash("hash")).thenReturn(Optional.of(convite));
        return convite;
    }
    @Test void conviteValidoAtivaEConsome() {
        var c = convite();
        service.autenticar(google("sub", "PESSOA@gmail.com", true), "hash");
        assertThat(usuario.getGoogleSub()).isEqualTo("sub");
        assertThat(usuario.getAtivadoEm()).isNotNull();
        assertThat(c.getUtilizadoEm()).isNotNull();
        assertThatThrownBy(() -> service.autenticar(google("sub", "pessoa@gmail.com", true), "hash")).isInstanceOf(OAuth2AuthenticationException.class);
    }
    @ParameterizedTest @ValueSource(strings = {"expirado", "revogado", "utilizado", "email", "vinculado", "ativado", "bloqueado", "inexistente"})
    void rejeitaConvitesInvalidos(String caso) {
        var c = convite();
        switch (caso) {
            case "expirado" -> when(convites.findByTokenHash("hash")).thenReturn(Optional.of(new ConviteUsuario(7, 1, "hash", OffsetDateTime.now().minusHours(2), OffsetDateTime.now().minusHours(1))));
            case "revogado" -> c.revogar();
            case "utilizado" -> c.utilizar(OffsetDateTime.now());
            case "vinculado" -> when(usuarios.findByGoogleSub("sub")).thenReturn(Optional.of(new Usuario()));
            case "ativado" -> usuario.setAtivadoEm(OffsetDateTime.now());
            case "bloqueado" -> usuario.setAtivo(false);
            case "inexistente" -> when(convites.usuarioDoToken("hash")).thenReturn(Optional.empty());
        }
        String email = caso.equals("email") ? "outra@gmail.com" : "pessoa@gmail.com";
        assertThatThrownBy(() -> service.autenticar(google("sub", email, true), "hash")).isInstanceOf(OAuth2AuthenticationException.class);
        assertThat(usuario.getGoogleSub()).isNull();
    }
}