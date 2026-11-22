package com.agendaSa.usuarios;

import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.controller.v1.UsuarioController;
import com.agendaSa.usuarios.dto.AtualizarUsuarioRequest;
import com.agendaSa.usuarios.dto.UsuarioResponse;
import com.agendaSa.usuarios.exception.EmailDuplicadoException;
import com.agendaSa.usuarios.exception.UsuarioExceptionHandler;
import com.agendaSa.usuarios.exception.UsuarioNaoEncontradoException;
import com.agendaSa.usuarios.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UsuarioController.class)
@Import({UsuarioExceptionHandler.class, com.agendaSa.auth.config.SecurityConfig.class})
@WithMockUser(roles = "ADMIN")
class UsuarioControllerTest {
    private static final String BASE = "/api/v1/usuarios";
    private static final String CRIACAO = """
            {"nome":"Ana","email":"ana@example.com","perfil":"PACIENTE","dadosPessoais":{"cpf":"52998224725","dataNascimento":"1990-05-20"}}
            """;
    @Autowired MockMvc mvc;
    @MockitoBean UsuarioService service;
    @MockitoBean com.agendaSa.usuarios.repository.UsuarioRepository repository;
    @MockitoBean com.agendaSa.auth.service.IdentidadeGoogleService identidades;
    @MockitoBean org.springframework.security.oauth2.client.registration.ClientRegistrationRepository clients;

    @ParameterizedTest
    @EnumSource(Perfil.class)
    void criaComLocationESemSenha(Perfil perfil) throws Exception {
        when(service.criar(any())).thenReturn(response(perfil));
        mvc.perform(post(BASE).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(CRIACAO.replace("PACIENTE", perfil.name())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost" + BASE + "/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.perfil").value(perfil.name()))
                .andExpect(jsonPath("$.criadoEm").exists())
                .andExpect(jsonPath("$.atualizadoEm").exists())
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senha_hash").doesNotExist());
    }

    @Test
    void listaComPaginacaoPadrao() throws Exception {
        var pageable = PageRequest.of(0, 20, Sort.by("id").ascending());
        when(service.listar(pageable)).thenReturn(new PageImpl<>(List.of(response(Perfil.PACIENTE)), pageable, 1));
        mvc.perform(get(BASE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].senha").doesNotExist());
    }

    @Test
    void listaComPaginacaoEOrdenacaoSolicitadas() throws Exception {
        var pageable = PageRequest.of(2, 5, Sort.by("nome").descending());
        when(service.listar(pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));
        mvc.perform(get(BASE).param("page", "2").param("size", "5").param("sort", "nome,desc"))
                .andExpect(status().isOk());
        verify(service).listar(pageable);
    }

    @Test
    void buscaUsuarioSemExporSenha() throws Exception {
        when(service.buscar(1)).thenReturn(response(Perfil.PACIENTE));
        mvc.perform(get(BASE + "/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.senha").doesNotExist());
    }

    @Test
    void atualizaSemExigirSenha() throws Exception {
        when(service.atualizar(eq(1L), any())).thenReturn(response(Perfil.PACIENTE));
        mvc.perform(put(BASE + "/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Ana","email":"ana@example.com","perfil":"PACIENTE","ativo":true}
                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.senha").doesNotExist());
        verify(service).atualizar(1, new AtualizarUsuarioRequest("Ana", "ana@example.com", Perfil.PACIENTE, true));
    }

    @Test
    void desativaSemCorpo() throws Exception {
        mvc.perform(delete(BASE + "/1").with(csrf())).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(service).desativar(1);
    }

    @Test
    void traduzNaoEncontradoNasOperacoesPorId() throws Exception {
        when(service.buscar(99)).thenThrow(new UsuarioNaoEncontradoException(99));
        when(service.atualizar(eq(99L), any())).thenThrow(new UsuarioNaoEncontradoException(99));
        doThrow(new UsuarioNaoEncontradoException(99)).when(service).desativar(99);
        mvc.perform(get(BASE + "/99")).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
        mvc.perform(put(BASE + "/99").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nome":"Ana","email":"ana@example.com","perfil":"PACIENTE","ativo":true}
                        """ )).andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/99").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void traduzEmailDuplicado() throws Exception {
        when(service.criar(any())).thenThrow(new EmailDuplicadoException());
        mvc.perform(post(BASE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CRIACAO))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{invalido}", "{\"nome\":\"Ana\",\"email\":\"invalid\",\"perfil\":\"PACIENTE\"}", "{\"nome\":\"Ana\",\"email\":\"ana@example.com\",\"perfil\":\"RECEPCIONISTA\"}"})
    void rejeitaCorpoInvalido(String corpo) throws Exception {
        mvc.perform(post(BASE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void exigeAtivoNaAtualizacao() throws Exception {
        mvc.perform(put(BASE + "/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CRIACAO))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros").isArray());
        verifyNoInteractions(service);
    }

    @Test void rejeitaNomeEmailAcimaDosLimites() throws Exception {
        for (String corpo : List.of(CRIACAO.replace("Ana", "a".repeat(121)),
                CRIACAO.replace("ana@example.com", "a".repeat(245) + "@example.com"))) {
            mvc.perform(post(BASE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=abc", "size=0", "size=101", "sort=senha,asc", "sort=nome,invalido", "sort=id"})
    void rejeitaPaginacaoOuOrdenacaoInvalida(String parametro) throws Exception {
        String[] partes = parametro.split("=", 2);
        mvc.perform(get(BASE).param(partes[0], partes[1])).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(service);
    }

    @Test
    void rejeitaIdInvalido() throws Exception {
        mvc.perform(get(BASE + "/0")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/abc")).andExpect(status().isBadRequest());
    }

    @Test
    @org.springframework.security.test.context.support.WithAnonymousUser
    void exigeAutenticacao() throws Exception {
        mvc.perform(get(BASE).accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "PACIENTE")
    void pacienteNaoPodeAdministrarUsuarios() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(CRIACAO))
                .andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/1").contentType(MediaType.APPLICATION_JSON).content(CRIACAO))
                .andExpect(status().isForbidden());
        mvc.perform(delete(BASE + "/1")).andExpect(status().isForbidden());
        mvc.perform(get(BASE)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void administradorPrecisaCsrf() throws Exception {
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(CRIACAO))
                .andExpect(status().isForbidden());
    }

    @Test
    @org.springframework.security.test.context.support.WithAnonymousUser
    void cadastroNaoPermiteAcessoAnonimo() throws Exception {
        mvc.perform(post(BASE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CRIACAO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    private UsuarioResponse response(Perfil perfil) {
        OffsetDateTime data = OffsetDateTime.parse("2026-10-28T12:00:00-03:00");
        return new UsuarioResponse(1, "Ana", "ana@example.com", perfil, true, data, data, "PENDENTE", false, null);
    }
}
