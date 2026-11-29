package com.agendaSa.auth;

import com.agendaSa.auth.config.SecurityConfig;
import com.agendaSa.auth.controller.AuthController;
import com.agendaSa.auth.service.IdentidadeGoogleService;
import com.agendaSa.convites.controller.ConviteController;
import com.agendaSa.convites.dto.ConviteResponse;
import com.agendaSa.convites.service.ConviteService;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.test.context.*;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.web.servlet.*;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.time.OffsetDateTime;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = SecurityTest.Config.class)
@TestPropertySource(properties = {"app.frontend-url=http://localhost:5173", "app.cors.allowed-origins=http://localhost:5173", "app.convites.base-url=http://localhost:8080"})
class SecurityTest {
    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false) @EnableWebSecurity @EnableWebMvc
    @Import({SecurityConfig.class, AuthController.class, ConviteController.class,
        com.agendaSa.usuarios.controller.v1.DadosPessoaisController.class,
        com.agendaSa.usuarios.controller.v1.MeuUsuarioController.class,
        com.agendaSa.usuarios.exception.UsuarioExceptionHandler.class})
    static class Config {
        @Bean com.agendaSa.usuarios.service.DadosPessoaisService dados() { return mock(com.agendaSa.usuarios.service.DadosPessoaisService.class); }
        @Bean com.agendaSa.usuarios.service.MeuUsuarioService meu() { return mock(com.agendaSa.usuarios.service.MeuUsuarioService.class); }
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean IdentidadeGoogleService identidades() { return mock(IdentidadeGoogleService.class); }
        @Bean ConviteService convites() { return mock(ConviteService.class); }
        @Bean ClientRegistrationRepository clients() {
            return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google").clientId("test").clientSecret("test").build());
        }
    }
    @Autowired WebApplicationContext context;
    @Autowired UsuarioRepository usuarios;
    @Autowired ConviteService convites;
    @Autowired com.agendaSa.usuarios.service.DadosPessoaisService dados;
    @Autowired com.agendaSa.usuarios.service.MeuUsuarioService meu;
    MockMvc mvc;
    Usuario usuario;
    @BeforeEach void setup() {
        reset(usuarios, convites, dados, meu);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        usuario = new Usuario(); usuario.setId(1); usuario.setGoogleSub("sub"); usuario.setAtivo(true);
        usuario.setPerfil(Perfil.ADMIN); usuario.setAtivadoEm(OffsetDateTime.now());
        when(usuarios.findByGoogleSub("sub")).thenReturn(Optional.of(usuario));
    }
    @Test void semAutenticacao401() throws Exception { mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized()); }
    @Test void basicNaoAutentica() throws Exception { mvc.perform(get("/api/v1/auth/me").with(httpBasic("admin", "senha"))).andExpect(status().isUnauthorized()); }
    @Test void jwtLegadoNaoAutentica() throws Exception { mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.legacy.token")).andExpect(status().isUnauthorized()); }
    @Test void consultaUsuarioOidc() throws Exception {
        mvc.perform(get("/api/v1/auth/me").with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub", "pessoa@gmail.com", true))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value("ADMIN"));
    }
    @Test void bloqueioRevogaSessao() throws Exception {
        usuario.setAtivo(false);
        mvc.perform(get("/api/v1/auth/me").with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub", "pessoa@gmail.com", true)))).andExpect(status().isUnauthorized());
    }
    @Test void administradorEmiteConvite() throws Exception {
        when(convites.emitir(2, 1)).thenReturn(new ConviteResponse(1L, 2, 1, null, null, "PENDENTE", "https://example.com/convite/test", java.util.List.of()));
        mvc.perform(post("/api/v1/usuarios/2/convites").with(csrf()).with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub", "pessoa@gmail.com", true))))
                .andExpect(status().isCreated());
        verify(convites).emitir(2, 1);
    }
    @ParameterizedTest @EnumSource(value = Perfil.class, names = {"MEDICO", "PACIENTE"})
    void perfilDoBancoPrevaleceSobreSessao(Perfil perfil) throws Exception {
        usuario.setPerfil(perfil);
        mvc.perform(post("/api/v1/usuarios/2/convites").with(csrf()).with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub", "pessoa@gmail.com", true))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(convites);
    }
    @Test void csrfObrigatorio() throws Exception {
        mvc.perform(post("/api/v1/usuarios/2/convites").with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub", "pessoa@gmail.com", true))))
                .andExpect(status().isForbidden());
    }
    @Test void csrfRejeitadoTemCodigoSeguro() throws Exception {
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
    }
    @Test void origemPermitidaRecebeCredenciais() throws Exception {
        mvc.perform(options("/api/v1/usuarios").header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "X-CSRF-TOKEN"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }
    @Test void conviteInvalidoRetornaAoFrontend() throws Exception {
        when(convites.validarToken("invalido")).thenThrow(ConviteService.invalido());
        mvc.perform(get("/convite/invalido")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost:5173?auth_error=invite_invalid"));
    }
    @Test void logoutInvalidaSessao() throws Exception {
        var session = new org.springframework.mock.web.MockHttpSession();
        mvc.perform(post("/api/v1/auth/logout").session(session).with(csrf()).with(oidcLogin())).andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }
    @Test void iniciaFluxoGoogleComStateENonce() throws Exception {
        mvc.perform(get("/oauth2/authorization/google")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.startsWith("https://accounts.google.com/o/oauth2/v2/auth"),
                        org.hamcrest.Matchers.containsString("state="), org.hamcrest.Matchers.containsString("nonce="),
                        org.hamcrest.Matchers.containsString("response_type=code"))));
    }
    @Test void callbackSemStateNaoAutentica() throws Exception {
        mvc.perform(get("/login/oauth2/code/google").param("code", "falso"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("http://localhost:5173?auth_error=login_failed"));
    }
    @Test void statusECsrfPublicos() throws Exception {
        mvc.perform(get("/api/v1/auth/status")).andExpect(status().isOk()).andExpect(jsonPath("$.autenticado").value(false));
        mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
    }

    @ParameterizedTest @EnumSource(Perfil.class)
    void todosConsultamPropriosDadosSemIdDoCliente(Perfil perfil) throws Exception {
        usuario.setPerfil(perfil);
        when(meu.dadosPessoais("sub")).thenReturn(new com.agendaSa.usuarios.dto.DadosPessoaisResponse(1,"Pessoa","pessoa@example.com",null,null,null,null,false));
        mvc.perform(get("/api/v1/usuarios/me/dados-pessoais").with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub","pessoa@example.com",true))))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
        verify(meu).dadosPessoais("sub");
    }
    @ParameterizedTest @EnumSource(value=Perfil.class,names={"MEDICO","PACIENTE"})
    void naoConsultaDadosDeOutroUsuario(Perfil perfil) throws Exception {
        usuario.setPerfil(perfil);
        mvc.perform(get("/api/v1/usuarios/2/dados-pessoais").with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub","pessoa@example.com",true))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(dados);
    }
    @ParameterizedTest @EnumSource(Perfil.class)
    void cadastroProprioRejeitaCpfNascimentoEEmail(Perfil perfil) throws Exception {
        usuario.setPerfil(perfil);
        for (String field : java.util.List.of("cpf","dataNascimento","email","perfil")) {
            mvc.perform(patch("/api/v1/usuarios/me").with(csrf()).with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub","pessoa@example.com",true)))
                    .contentType("application/json").content("{\"nome\":\"Pessoa\",\""+field+"\":\"valor-nao-permitido\"}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(meu);
    }
    @Test void administradorConsultaQualquerRegistro() throws Exception {
        mvc.perform(get("/api/v1/usuarios/2/dados-pessoais").with(oidcLogin().oidcUser(IdentidadeGoogleServiceTest.google("sub","pessoa@example.com",true))))
                .andExpect(status().isOk());
        verify(dados).consultar(2);
    }
}
