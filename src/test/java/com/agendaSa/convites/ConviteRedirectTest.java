package com.agendaSa.convites;

import com.agendaSa.auth.config.SecurityConfig;
import com.agendaSa.convites.controller.ConviteController;
import com.agendaSa.convites.service.ConviteService;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.filter.ForwardedHeaderFilter;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ConviteRedirectTest {
    private static final String TOKEN = "A".repeat(43);
    private ConviteService service;
    private ConviteController controller;
    private MockMvc mvc;

    @BeforeEach void setup() {
        service = mock(ConviteService.class);
        when(service.validarToken(TOKEN)).thenReturn("fictitious-invitation-hash");
        controller = new ConviteController(service, mock(UsuarioRepository.class));
        ReflectionTestUtils.setField(controller, "frontendUrl", "https://agenda.example");
        ReflectionTestUtils.setField(controller, "publicBackendUrl", "https://agenda.example/");
        mvc = MockMvcBuilders.standaloneSetup(controller).addFilters(new ForwardedHeaderFilter()).build();
    }

    @Test void desenvolvimentoLocalPreservaInicioNoBackend8080() throws Exception {
        ReflectionTestUtils.setField(controller, "publicBackendUrl", "http://localhost:8080/");
        mvc.perform(get("/convite/" + TOKEN))
                .andExpect(redirectedUrl("http://localhost:8080/oauth2/authorization/google"))
                .andExpect(request().sessionAttribute(SecurityConfig.CONVITE_PENDENTE, "fictitious-invitation-hash"));
    }

    @ParameterizedTest @ValueSource(strings = {"api.example.onrender.com", "untrusted.example", "agenda.example"})
    void conviteIniciaGoogleNaOrigemPublicaMesmoComHostDoProxy(String forwardedHost) throws Exception {
        mvc.perform(get("/convite/" + TOKEN)
                        .header("X-Forwarded-Proto", "https").header("X-Forwarded-Host", forwardedHost))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("https://agenda.example/oauth2/authorization/google"))
                .andExpect(request().sessionAttribute(SecurityConfig.CONVITE_PENDENTE, "fictitious-invitation-hash"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }

    @Test void conviteInvalidoContinuaVoltandoAoPainelSemCriarContexto() throws Exception {
        when(service.validarToken(TOKEN)).thenThrow(ConviteService.invalido());
        mvc.perform(get("/convite/" + TOKEN).header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "api.example.onrender.com"))
                .andExpect(redirectedUrl("https://agenda.example?auth_error=invite_invalid"))
                .andExpect(request().sessionAttributeDoesNotExist(SecurityConfig.CONVITE_PENDENTE));
    }
}
