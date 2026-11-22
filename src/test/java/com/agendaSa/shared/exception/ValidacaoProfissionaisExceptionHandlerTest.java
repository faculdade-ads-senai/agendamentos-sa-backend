package com.agendaSa.shared.exception;

import com.agendaSa.agendas.controller.v1.AgendaController;
import com.agendaSa.agendas.service.AgendaService;
import com.agendaSa.medicos.controller.v1.MedicoController;
import com.agendaSa.medicos.dto.MedicoRequest;
import com.agendaSa.medicos.exception.*;
import com.agendaSa.medicos.service.MedicoService;
import com.agendaSa.usuarios.controller.v1.UsuarioController;
import com.agendaSa.usuarios.exception.UsuarioExceptionHandler;
import com.agendaSa.usuarios.service.UsuarioService;
import jakarta.validation.Validation;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ValidacaoProfissionaisExceptionHandlerTest {
    private MockMvc mvc;
    private MedicoService medicos;

    @BeforeEach void preparar() {
        medicos = mock(MedicoService.class);
        mvc = MockMvcBuilders.standaloneSetup(new MedicoController(medicos),
                        new AgendaController(mock(AgendaService.class)),
                        new UsuarioController(mock(UsuarioService.class)))
                .setControllerAdvice(new UsuarioExceptionHandler(), new MedicoExceptionHandler(),
                        new ValidacaoProfissionaisExceptionHandler()).build();
    }

    @Test void validacaoDeMedicosUsaHandlerRestrito() throws Exception {
        mvc.perform(post("/api/v1/medicos").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Dados da requisição inválidos"))
                .andExpect(jsonPath("$.erros").isArray());
    }
    @Test void validacaoDeAgendaUsaHandlerRestrito() throws Exception {
        mvc.perform(put("/api/v1/medicos/5/agenda").contentType("application/json")
                        .content("{\"janelas\":[{\"diaSemana\":1,\"horaInicio\":\"08:00\",\"horaFim\":\"12:00\",\"duracaoMinutos\":20}]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros").isArray());
    }
    @Test void usuariosContinuamComAMensagemOriginal() throws Exception {
        mvc.perform(post("/api/v1/usuarios").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Dados do usuário inválidos"))
                .andExpect(jsonPath("$.erros").isArray());
    }
    @Test void validacaoDoServiceDeMedicosRetorna400() throws Exception {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var erros = factory.getValidator().validate(new MedicoRequest(null,null,null,null,null));
            when(medicos.cadastrar(any())).thenThrow(new ConstraintViolationException(erros));
            mvc.perform(post("/api/v1/medicos").contentType("application/json")
                            .content("{\"nome\":\"Teste\",\"email\":\"teste@example.com\",\"crm\":\"123\",\"ufCrm\":\"SC\",\"especialidade\":\"Clínica\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Dados da requisição inválidos"))
                    .andExpect(jsonPath("$.erros").isArray());
        }
    }
    @Test void medicoNaoEncontradoContinuaComHandlerDoModulo() throws Exception {
        when(medicos.buscar(99L)).thenThrow(new MedicoNaoEncontradoException(99L));
        mvc.perform(get("/api/v1/medicos/99")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Médico não encontrado: 99"));
    }
    @Test void parametrosInvalidosDaAgendaRetornam400ComCampo() throws Exception {
        mvc.perform(get("/api/v1/medicos/0/agenda")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Parâmetros da requisição inválidos"))
                .andExpect(jsonPath("$.erros[0].campo").value("medicoId"));
    }
}
