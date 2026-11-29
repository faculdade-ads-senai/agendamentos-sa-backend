package com.agendaSa.auth;

import com.agendaSa.auth.config.SecurityConfig;
import com.agendaSa.auth.controller.AuthController;
import com.agendaSa.auth.service.IdentidadeGoogleService;
import com.agendaSa.convites.controller.ConviteController;
import com.agendaSa.convites.model.ConviteUsuario;
import com.agendaSa.convites.repository.ConviteRepository;
import com.agendaSa.convites.service.ConviteService;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = ConviteLoginFlowTest.Config.class)
@TestPropertySource(properties = {"app.frontend-url=https://agenda.example", "app.cors.allowed-origins=https://agenda.example", "app.convites.base-url=https://agenda.example"})
class ConviteLoginFlowTest {
    private static final String TOKEN = "A".repeat(43);
    private static final String HASH = "fictitious-invitation-hash";

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    @EnableWebSecurity @EnableWebMvc
    @Import({SecurityConfig.class, AuthController.class, ConviteController.class})
    static class Config {
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean ConviteRepository repository() { return mock(ConviteRepository.class); }
        @Bean ConviteService convites() { return mock(ConviteService.class); }
        @Bean IdentidadeGoogleService identidades(UsuarioRepository usuarios, ConviteRepository repository) {
            return new IdentidadeGoogleService(usuarios, repository);
        }
        @Bean ClientRegistrationRepository clients() {
            return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId("fictitious-client").clientSecret("fictitious-secret")
                    .redirectUri("https://agenda.example/login/oauth2/code/google").build());
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired SecurityFilterChain chain;
    @Autowired UsuarioRepository usuarios;
    @Autowired ConviteRepository repository;
    @Autowired ConviteService convites;
    MockMvc mvc;
    Usuario usuario;
    ConviteUsuario convite;
    OidcUser google;

    @BeforeEach void setup() {
        reset(usuarios, repository, convites);
        usuario = new Usuario(); usuario.setId(7); usuario.setNome("Pessoa fictícia");
        usuario.setEmail("person@example.com"); usuario.setAtivo(true); usuario.setPerfil(Perfil.PACIENTE);
        convite = new ConviteUsuario(7, 1, HASH, OffsetDateTime.now(), OffsetDateTime.now().plusHours(1));
        when(convites.validarToken(TOKEN)).thenReturn(HASH);
        when(repository.usuarioDoToken(HASH)).thenReturn(Optional.of(7L));
        when(repository.findByTokenHash(HASH)).thenReturn(Optional.of(convite));
        when(usuarios.lockById(7)).thenReturn(Optional.of(usuario));
        when(usuarios.findByGoogleSub("fictitious-sub")).thenAnswer(call ->
                "fictitious-sub".equals(usuario.getGoogleSub()) ? Optional.of(usuario) : Optional.empty());
        when(usuarios.findByEmailIgnoreCase(usuario.getEmail())).thenReturn(Optional.of(usuario));
        google = IdentidadeGoogleServiceTest.google("fictitious-sub", usuario.getEmail(), true);
        // Only Google token exchange/verification is simulated. The existing filter,
        // invitation context, identity rules and success/failure handlers execute normally.
        var filter = chain.getFilters().stream().filter(OAuth2LoginAuthenticationFilter.class::isInstance)
                .map(OAuth2LoginAuthenticationFilter.class::cast).findFirst().orElseThrow();
        filter.setAuthenticationManager(authentication -> {
            var login = (OAuth2LoginAuthenticationToken) authentication;
            assertThat(login.getAuthorizationExchange().getAuthorizationResponse().getState())
                    .isEqualTo(login.getAuthorizationExchange().getAuthorizationRequest().getState());
            var accessToken = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER,
                    "fictitious-access-token", Instant.now(), Instant.now().plusSeconds(60));
            return new OAuth2LoginAuthenticationToken(login.getClientRegistration(), login.getAuthorizationExchange(),
                    google, google.getAuthorities(), accessToken);
        });
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private MockHttpServletRequestBuilder https(String path) {
        return get(path).secure(true).with(request -> {
            request.setScheme("https"); request.setServerName("agenda.example"); request.setServerPort(443);
            return request;
        });
    }

    private record Attempt(MockHttpSession session, String state) {}

    private Attempt begin(boolean invitation) throws Exception {
        MockHttpSession session = new MockHttpSession();
        if (invitation) mvc.perform(https("/convite/" + TOKEN).session(session))
                .andExpect(redirectedUrl("https://agenda.example/oauth2/authorization/google"));
        var start = mvc.perform(https("/oauth2/authorization/google").session(session))
                .andExpect(status().is3xxRedirection()).andReturn();
        String query = URI.create(start.getResponse().getRedirectedUrl()).getRawQuery();
        String state = List.of(query.split("&")).stream().filter(part -> part.startsWith("state="))
                .map(part -> URLDecoder.decode(part.substring(6), StandardCharsets.UTF_8)).findFirst().orElseThrow();
        return new Attempt(session, state);
    }

    @ParameterizedTest @EnumSource(Perfil.class)
    void conviteAtivaContaERecuperaSessaoNoMe(Perfil perfil) throws Exception {
        usuario.setPerfil(perfil);
        var attempt = begin(true);
        assertThat(attempt.session().getAttribute(SecurityConfig.CONVITE_STATE + attempt.state())).isEqualTo(HASH);
        mvc.perform(https("/login/oauth2/code/google").session(attempt.session())
                        .param("state", attempt.state()).param("code", "fictitious-code"))
                .andExpect(redirectedUrl("https://agenda.example"));
        assertThat(convite.getUtilizadoEm()).isNotNull();
        assertThat(usuario.getAtivadoEm()).isNotNull();
        mvc.perform(https("/api/v1/auth/me").session(attempt.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value(perfil.name()));
    }

    @Test void masterContinuaEntrandoSemConvite() throws Exception {
        usuario.setMaster(true); usuario.setPerfil(Perfil.ADMIN);
        var attempt = begin(false);
        mvc.perform(https("/login/oauth2/code/google").session(attempt.session())
                        .param("state", attempt.state()).param("code", "fictitious-code"))
                .andExpect(redirectedUrl("https://agenda.example"));
        mvc.perform(https("/api/v1/auth/me").session(attempt.session())).andExpect(status().isOk());
        assertThat(convite.getUtilizadoEm()).isNull();
    }

    @Test void conviteSemSessaoNoRetornoPermanecePendente() throws Exception {
        var attempt = begin(true);
        mvc.perform(https("/login/oauth2/code/google").param("state", attempt.state()).param("code", "fictitious-code"))
                .andExpect(redirectedUrl("https://agenda.example?auth_error=login_failed"));
        assertThat(convite.getUtilizadoEm()).isNull();
        assertThat(usuario.getAtivadoEm()).isNull();
        mvc.perform(https("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test void loginDiretoNaoAtivaContaPendente() throws Exception {
        var attempt = begin(false);
        mvc.perform(https("/login/oauth2/code/google").session(attempt.session())
                        .param("state", attempt.state()).param("code", "fictitious-code"))
                .andExpect(redirectedUrl("https://agenda.example?auth_error=login_failed"));
        assertThat(convite.getUtilizadoEm()).isNull();
        assertThat(usuario.getAtivadoEm()).isNull();
    }

    @Test void contaGoogleDiferenteNaoConsomeConvite() throws Exception {
        google = IdentidadeGoogleServiceTest.google("fictitious-sub", "other@example.com", true);
        var attempt = begin(true);
        mvc.perform(https("/login/oauth2/code/google").session(attempt.session())
                        .param("state", attempt.state()).param("code", "fictitious-code"))
                .andExpect(redirectedUrl("https://agenda.example?auth_error=login_failed"));
        assertThat(convite.getUtilizadoEm()).isNull();
        assertThat(usuario.getAtivadoEm()).isNull();
    }
}
