package com.agendaSa.agendas;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.agendaSa.agendas.config.AgendaConfig;
import com.agendaSa.agendas.controller.v1.AgendaController;
import com.agendaSa.agendas.dto.AgendaMedicoResponse;
import com.agendaSa.agendas.exception.*;
import com.agendaSa.agendas.service.AgendaService;
import com.agendaSa.usuarios.exception.UsuarioExceptionHandler;

import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;

class AgendaControllerTest {
    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({
        AgendaController.class,
        AgendaConfig.class,
        AgendaExceptionHandler.class,
        UsuarioExceptionHandler.class
    })
    static class Config {
        @Bean
        AgendaService service() {
            return mock(AgendaService.class);
        }

        @Bean
        SecurityFilterChain security(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(a -> a.anyRequest().authenticated()).build();
        }
    }

    AnnotationConfigWebApplicationContext context;
    MockMvc mvc;
    AgendaService service;

    @BeforeEach
    void preparar() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        service = context.getBean(AgendaService.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void fechar() {
        context.close();
    }

    @Test
    void pacienteConsultaAgenda() throws Exception {
        when(service.consultar(1L)).thenReturn(new AgendaMedicoResponse(1L, List.of()));
        mvc.perform(get("/api/v1/medicos/1/agenda").with(user("paciente").roles("PACIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medicoId").value(1));
    }

    @Test
    void pacienteNaoAlteraAgenda() throws Exception {
        mvc.perform(
                        put("/api/v1/medicos/1/agenda")
                                .with(user("paciente").roles("PACIENTE"))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"janelas\":[]}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void administradorAlteraAgenda() throws Exception {
        when(service.substituir(eq(1L), any())).thenReturn(new AgendaMedicoResponse(1L, List.of()));
        mvc.perform(
                        put("/api/v1/medicos/1/agenda")
                                .with(user("admin").roles("ADMINISTRADOR"))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"janelas\":[]}"))
                .andExpect(status().isOk());
    }

    @Test
    void janelaInvalidaRetorna400() throws Exception {
        mvc.perform(
                        put("/api/v1/medicos/1/agenda")
                                .with(user("admin").roles("ADMINISTRADOR"))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"janelas\":[{\"diaSemana\":9}]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void dataInvalidaRetorna400() throws Exception {
        mvc.perform(
                        get("/api/v1/medicos/1/horarios-disponiveis?data=invalida")
                                .with(user("paciente")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void medicoAusenteRetorna404() throws Exception {
        when(service.consultar(99L))
                .thenThrow(new AgendaException(HttpStatus.NOT_FOUND, "Médico não encontrado"));
        mvc.perform(get("/api/v1/medicos/99/agenda").with(user("paciente")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
    }

    @Test
    void pacienteNaoVeMotivosDeBloqueios() throws Exception {
        mvc.perform(get("/api/v1/medicos/1/bloqueios").with(user("paciente").roles("PACIENTE")))
                .andExpect(status().isForbidden());
    }
}
