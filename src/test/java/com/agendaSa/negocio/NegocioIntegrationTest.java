package com.agendaSa.negocio;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.agendaSa.auth.IdentidadeGoogleServiceTest;
import com.agendaSa.integracoes.googleagenda.*;
import com.agendaSa.notificacoes.NotificacaoService;
import com.agendaSa.outbox.*;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest(
        properties = {
            "spring.config.import=",
            "app.outbox.enabled=false",
            "app.google-agenda.enabled=true",
            "app.google-agenda.key-version=test",
            "app.google-agenda.encryption-key=BAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQ=",
            "app.google-agenda.return-uri=http://localhost:5173",
            "app.data.encryption-key=AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI=",
            "app.data.key-version=test",
            "app.data.hmac-key=AwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwM=",
            "app.master.email=master-test@example.com",
            "spring.security.oauth2.client.registration.google.client-id=test",
            "spring.security.oauth2.client.registration.google.client-secret=test"
        })
@AutoConfigureMockMvc
@org.springframework.test.annotation.DirtiesContext
class NegocioIntegrationTest {
    @Test
    void credenciaisCalendarioSaoAsDoSso() {
        assertThat(calendarConfig.clientId()).isEqualTo("test");
        assertThat(calendarConfig.clientSecret()).isEqualTo("test");
    }

    @Test
    void loginPadraoNaoSolicitaCalendario() throws Exception {
        var response =
                mvc.perform(get("/oauth2/authorization/google"))
                        .andExpect(status().isFound())
                        .andReturn()
                        .getResponse();
        var params =
                org.springframework.web.util.UriComponentsBuilder.fromUriString(
                                response.getRedirectedUrl())
                        .build()
                        .getQueryParams();
        assertThat(params.getFirst("scope"))
                .contains("openid", "email", "profile")
                .doesNotContain("calendar");
        assertThat(params.getFirst("client_id")).isEqualTo(calendarConfig.clientId());
    }

    @Autowired GoogleAgendaConfig.Properties calendarConfig;

    @Test
    void conexaoDeOutroClienteExigeReconexaoSemUsarRefreshAntigo() throws Exception {
        calendar.conectar(3, "sub3", "cliente-antigo", crypto.encrypt(3, "refresh-antigo"));
        mvc.perform(get("/api/v1/integracoes/google-agenda/status").with(login(3)))
                .andExpect(jsonPath("$.conectado").value(false))
                .andExpect(jsonPath("$.requerReconexao").value(true));
        consulta();
        assertThatThrownBy(() -> sync.sincronizar(entregaGoogle())).isInstanceOf(GoogleFalha.class);
        assertThat(calendar.conexao(3).refresh()).isNull();
        verifyNoInteractions(google);
    }

    @Test
    void falhaNaRevogacaoNaoImpedeDesconexaoNemLogin() throws Exception {
        conectado();
        doThrow(new GoogleFalha("google_conexao", false)).when(google).revogar(anyString());
        mvc.perform(delete("/api/v1/integracoes/google-agenda").with(login(3)).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(calendar.conexao(3).refresh()).isNull();
        mvc.perform(get("/api/v1/auth/me").with(login(3))).andExpect(status().isOk());
    }

    static final EmbeddedPostgres PG = start();

    static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.builder().setPGStartupWait(Duration.ofMinutes(2)).start();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void db(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.datasource.password", () -> "");
    }

    @AfterAll
    static void close() throws Exception {
        PG.close();
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(
                    Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }

        @Bean
        @Primary
        GoogleGateway fakeGoogle() {
            return mock(GoogleGateway.class);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired GoogleGateway google;
    @Autowired CalendarStore calendar;
    @Autowired CalendarCrypto crypto;
    @Autowired CalendarSync sync;
    @Autowired EntregaStore entregas;
    @Autowired NotificacaoService notifications;
    @Autowired CalendarOAuthService oauth;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired OutboxService outbox;
    @Autowired com.agendaSa.auth.service.IdentidadeGoogleService identidades;

    @BeforeEach
    void fixtures() {
        // Este DataSource aponta exclusivamente para o PostgreSQL descartável desta classe.
        jdbc.execute(
                "TRUNCATE"
                    + " usuario,medico,agenda_medico,bloqueio_agenda,agendamento,notificacao,outbox_evento,outbox_entrega,google_agenda_conexao,google_agenda_evento,convite_usuario"
                    + " RESTART IDENTITY CASCADE");
        for (int i = 1; i <= 5; i++)
            jdbc.update(
                    "INSERT INTO usuario(id,nome,email,perfil,google_id,ativado_em) VALUES"
                            + " (?,?,?,?,?,CURRENT_TIMESTAMP)",
                    i,
                    "Pessoa " + i,
                    "p" + i + "@example.com",
                    i == 1 ? "ADMIN" : i == 2 || i == 5 ? "MEDICO" : "PACIENTE",
                    "sub" + i);
        jdbc.execute("SELECT setval(pg_get_serial_sequence('usuario','id'),5)");
        jdbc.execute(
                "INSERT INTO medico(id,usuario_id,crm,uf_crm,especialidade)"
                        + " VALUES(1,2,'100','SC','Geral'),(2,5,'200','SC','Geral')");
        jdbc.execute("SELECT setval(pg_get_serial_sequence('medico','id'),2)");
        jdbc.execute(
                "INSERT INTO"
                    + " agenda_medico(medico_id,dia_semana,hora_inicio,hora_fim,duracao_minutos)"
                    + " VALUES(1,1,'09:00','12:00',30),(2,1,'09:00','12:00',30)");
        reset(google);
        when(google.renovar(anyString())).thenReturn(Map.of("access_token", "fake-access"));
        when(google.evento(anyString(), anyString())).thenReturn(null);
    }

    org.springframework.test.web.servlet.request.RequestPostProcessor login(int id) {
        return oidcLogin()
                .oidcUser(
                        IdentidadeGoogleServiceTest.google(
                                "sub" + id, "p" + id + "@example.com", true));
    }

    ResultActions criar(int actor, int medico, String start) throws Exception {
        return mvc.perform(
                post("/api/v1/agendamentos")
                        .with(login(actor))
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"medicoId\":" + medico + ",\"inicio\":\"" + start + "\"}"));
    }

    long consulta() throws Exception {
        return tools.jackson.databind.json.JsonMapper.builder()
                .build()
                .readTree(
                        criar(3, 1, "2026-12-07T09:00:00-03:00")
                                .andExpect(status().isCreated())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                .get("id")
                .asLong();
    }

    void conectado() {
        calendar.conectar(3, "sub3", "test", crypto.encrypt(3, "fake-refresh"));
        jdbc.update(
                "UPDATE google_agenda_conexao SET autorizado_em='2026-01-01T00:00:00Z' WHERE"
                        + " usuario_id=3");
    }

    Entrega entregaGoogle() {
        return entregas.reivindicar().stream()
                .filter(e -> e.consumidor().equals("GOOGLE_AGENDA"))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void todasRotasDeMedicosAgendaBloqueio() throws Exception {
        mvc.perform(get("/api/v1/medicos").with(login(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/medicos/1").with(login(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Pessoa 2"));
        String novo =
                """
{"nome":"Medico novo","email":"novo@example.com","dadosPessoais":{"cpf":"52998224725","dataNascimento":"1990-01-01"},"crm":"300","ufCrm":"SC","especialidade":"Geral"}
""";
        mvc.perform(
                        post("/api/v1/medicos")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(novo))
                .andExpect(status().isCreated());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT cpf_criptografado FROM usuario WHERE"
                                        + " email='novo@example.com'",
                                String.class))
                .doesNotContain("52998224725");
        mvc.perform(
                        patch("/api/v1/medicos/1")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"especialidade\":\"Clinica\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/medicos/1/agenda").with(login(3))).andExpect(status().isOk());
        mvc.perform(
                        put("/api/v1/medicos/1/agenda")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        """
{"janelas":[{"diaSemana":1,"horaInicio":"09:00","horaFim":"12:00","duracaoMinutos":30}]}
"""))
                .andExpect(status().isOk());
        mvc.perform(
                        post("/api/v1/medicos/1/bloqueios")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        """
{"inicio":"2026-12-07T10:00:00-03:00","fim":"2026-12-07T11:00:00-03:00","motivo":"Indisponivel"}
"""))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/medicos/1/bloqueios").with(login(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/medicos/1/horarios-disponiveis?data=2026-12-07").with(login(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
        mvc.perform(delete("/api/v1/medicos/1/bloqueios/1").with(login(1)).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT ativo FROM bloqueio_agenda WHERE id=1", Boolean.class))
                .isFalse();
    }

    @Test
    void cadastroValidaModoEEmailGoogleProtegido() throws Exception {
        mvc.perform(
                        post("/api/v1/medicos")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        patch("/api/v1/medicos/1")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"email\":\"outro@example.com\"}"))
                .andExpect(status().isConflict());
        jdbc.update("UPDATE usuario SET nome='Nome corrigido' WHERE id=2");
        mvc.perform(get("/api/v1/medicos/1").with(login(1)))
                .andExpect(jsonPath("$.nome").value("Nome corrigido"));
    }

    @Test
    void csrfERoles() throws Exception {
        mvc.perform(
                        post("/api/v1/medicos")
                                .with(login(1))
                                .contentType("application/json")
                                .content("{}"))
                .andExpect(status().isForbidden());
        for (int id : List.of(2, 3)) {
            mvc.perform(
                            post("/api/v1/medicos")
                                    .with(login(id))
                                    .with(csrf())
                                    .contentType("application/json")
                                    .content("{}"))
                    .andExpect(status().isForbidden());
            mvc.perform(
                            put("/api/v1/medicos/1/agenda")
                                    .with(login(id))
                                    .with(csrf())
                                    .contentType("application/json")
                                    .content("{\"janelas\":[]}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/medicos/1/bloqueios").with(login(id)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/medicos")).andExpect(status().isUnauthorized());
    }

    @Test
    void agendamentoCompletoEPropriedade() throws Exception {
        long id = consulta();
        mvc.perform(get("/api/v1/agendamentos").with(login(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/agendamentos/me").with(login(2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/agendamentos/me").with(login(4)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/agendamentos/" + id).with(login(4)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/agendamentos/" + id).with(login(3))).andExpect(status().isOk());
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/reagendamento")
                                .with(login(3))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"inicio\":\"2026-12-07T10:00:00-03:00\"}"))
                .andExpect(status().isOk());
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/cancelamento")
                                .with(login(3))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"motivo\":\"Solicitado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class))
                .isEqualTo(3);
    }

    @Test
    void historicoDeConsultasIdentificaAutoresEmTodasAsAcoes() throws Exception {
        long id = consulta();
        mvc.perform(get("/api/v1/agendamentos/" + id).with(login(3)))
                .andExpect(jsonPath("$.historico[0].acao").value("AGENDAMENTO"))
                .andExpect(jsonPath("$.historico[0].responsavel.id").value(3))
                .andExpect(jsonPath("$.historico[0].responsavel.nome").value("Pessoa 3"))
                .andExpect(jsonPath("$.historico[0].responsavel.email").doesNotExist());
        mvc.perform(patch("/api/v1/agendamentos/" + id + "/reagendamento")
                        .with(login(1)).with(csrf()).contentType("application/json")
                        .content("{\"inicio\":\"2026-12-07T10:00:00-03:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historico[1].acao").value("REAGENDAMENTO"))
                .andExpect(jsonPath("$.historico[1].responsavel.id").value(1));
        mvc.perform(patch("/api/v1/agendamentos/" + id + "/cancelamento")
                        .with(login(2)).with(csrf()).contentType("application/json")
                        .content("{\"motivo\":\"Indisponibilidade\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historico[2].acao").value("CANCELAMENTO"))
                .andExpect(jsonPath("$.historico[2].responsavel.nome").value("Pessoa 2"));
        mvc.perform(get("/api/v1/agendamentos/me").with(login(3)))
                .andExpect(jsonPath("$.content[0].historico.length()").value(3))
                .andExpect(jsonPath("$.content[0].historico[2].responsavel.id").value(2));
        mvc.perform(get("/api/v1/agendamentos/" + id).with(login(4)))
                .andExpect(status().isNotFound());
    }

    @Test
    void conclusaoIdempotentePreservaResponsavelOriginal() throws Exception {
        long id = consulta();
        jdbc.update("UPDATE agendamento SET inicio='2026-12-01T09:00:00Z',fim='2026-12-01T09:30:00Z' WHERE id=?", id);
        mvc.perform(patch("/api/v1/agendamentos/" + id + "/conclusao").with(login(2)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historico[1].acao").value("CONCLUSAO"))
                .andExpect(jsonPath("$.historico[1].responsavel.id").value(2));
        mvc.perform(patch("/api/v1/agendamentos/" + id + "/conclusao").with(login(1)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historico.length()").value(2))
                .andExpect(jsonPath("$.historico[1].responsavel.id").value(2));
    }

    @Test
    void conclusaoLegadaNaoDeduzResponsavelPeloMedico() throws Exception {
        long id = consulta();
        jdbc.update("UPDATE agendamento SET status='CONCLUIDA',concluido_por_id=NULL,concluido_em=NULL WHERE id=?", id);
        mvc.perform(get("/api/v1/agendamentos/" + id).with(login(3)))
                .andExpect(jsonPath("$.historico[1].acao").value("CONCLUSAO"))
                .andExpect(jsonPath("$.historico[1].responsavel").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.historico[1].ocorridoEm").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void convitesRegistramEmissorRevogadorEReemissaoSemSobrescreverAutoria() throws Exception {
        jdbc.update("UPDATE usuario SET google_id=NULL,ativado_em=NULL WHERE id=4");
        jdbc.update("UPDATE usuario SET perfil='ADMIN' WHERE id=5");
        mvc.perform(post("/api/v1/usuarios/4/convites").with(login(1)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.historico[0].responsavel.id").value(1));
        String body = mvc.perform(post("/api/v1/usuarios/4/convites").with(login(5)).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = tools.jackson.databind.json.JsonMapper.builder().build().readTree(body).get("id").asLong();
        mvc.perform(delete("/api/v1/usuarios/4/convites/" + id).with(login(1)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/usuarios/4/convites/" + id).with(login(5)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/usuarios/4/convites").with(login(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].historico[0].responsavel.id").value(5))
                .andExpect(jsonPath("$[0].historico[1].acao").value("CONVITE_REVOGADO"))
                .andExpect(jsonPath("$[0].historico[1].responsavel.id").value(1))
                .andExpect(jsonPath("$[0].historico[1].ocorridoEm").isNotEmpty())
                .andExpect(jsonPath("$[1].historico[1].responsavel.id").value(5))
                .andExpect(jsonPath("$[0].link").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get("/api/v1/usuarios/4/convites").with(login(3)))
                .andExpect(status().isForbidden());
    }

    @Test
    void alteracaoAdministrativaDeEmailRegistraAutorDaRevogacao() throws Exception {
        jdbc.update("UPDATE usuario SET google_id=NULL,ativado_em=NULL WHERE id=4");
        jdbc.update("UPDATE usuario SET perfil='ADMIN' WHERE id=5");
        mvc.perform(post("/api/v1/usuarios/4/convites").with(login(1)).with(csrf()))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/v1/usuarios/4").with(login(5)).with(csrf()).contentType("application/json")
                        .content("{\"nome\":\"Pessoa 4\",\"email\":\"novo4@example.com\",\"perfil\":\"PACIENTE\",\"ativo\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/usuarios/4/convites").with(login(1)))
                .andExpect(jsonPath("$[0].historico[1].acao").value("CONVITE_REVOGADO"))
                .andExpect(jsonPath("$[0].historico[1].responsavel.id").value(5));
    }

    @Test
    void conviteUtilizadoIdentificaDestinatarioValidadoPeloGoogle() throws Exception {
        jdbc.update("UPDATE usuario SET google_id=NULL,ativado_em=NULL WHERE id=4");
        String body = mvc.perform(post("/api/v1/usuarios/4/convites").with(login(1)).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String link = tools.jackson.databind.json.JsonMapper.builder().build().readTree(body).get("link").asText();
        String token = link.substring(link.lastIndexOf('/') + 1);
        identidades.autenticar(IdentidadeGoogleServiceTest.google("sub-convite-4", "p4@example.com", true), com.agendaSa.convites.service.ConviteService.hash(token));
        mvc.perform(get("/api/v1/usuarios/4/convites").with(login(1)))
                .andExpect(jsonPath("$[0].historico[1].acao").value("CONVITE_UTILIZADO"))
                .andExpect(jsonPath("$[0].historico[1].responsavel.nome").value("Pessoa 4"));
    }

    @Test
    void conviteLegadoRevogadoNaoAtribuiRevogacaoAoEmissor() throws Exception {
        jdbc.update("INSERT INTO convite_usuario(usuario_id,administrador_id,token_hash,criado_em,expira_em,revogado) VALUES (4,1,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP+INTERVAL '1 day',true)", "a".repeat(64));
        mvc.perform(get("/api/v1/usuarios/4/convites").with(login(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].historico[0].responsavel.id").value(1))
                .andExpect(jsonPath("$[0].historico[1].responsavel").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].historico[1].ocorridoEm").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void pacientePendenteNaoPodeSerAgendadoNemPeloAdmin() throws Exception {
        jdbc.update("UPDATE usuario SET ativado_em=NULL,google_id=NULL WHERE id=4");
        mvc.perform(
                        post("/api/v1/agendamentos")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        "{\"medicoId\":1,\"pacienteId\":4,\"inicio\":\"2026-12-07T09:00:00-03:00\"}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void validaHorariosConflitosEPaginacao() throws Exception {
        consulta();
        criar(4, 1, "2026-12-07T09:00:00-03:00").andExpect(status().isConflict());
        criar(4, 1, "2026-12-07T09:15:00-03:00").andExpect(status().isUnprocessableContent());
        criar(2, 1, "2026-12-07T09:00:00-03:00").andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/agendamentos?size=101").with(login(1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelamentoExigeMotivoEPrazoPaciente() throws Exception {
        long id = consulta();
        jdbc.update(
                "UPDATE agendamento SET"
                    + " inicio='2026-12-02T08:00:00-03:00',fim='2026-12-02T08:30:00-03:00' WHERE"
                    + " id=?",
                id);
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/cancelamento")
                                .with(login(3))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"motivo\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/cancelamento")
                                .with(login(3))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"motivo\":\"Solicitado\"}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/cancelamento")
                                .with(login(2))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"motivo\":\"Solicitado\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void conclusaoManualDepoisDoFim() throws Exception {
        long id = consulta();
        mvc.perform(patch("/api/v1/agendamentos/" + id + "/conclusao").with(login(2)).with(csrf()))
                .andExpect(status().isUnprocessableContent());
        jdbc.update(
                "UPDATE agendamento SET"
                    + " inicio='2026-11-30T09:00:00-03:00',fim='2026-11-30T10:00:00-03:00' WHERE"
                    + " id=?",
                id);
        for (int i = 0; i < 2; i++)
            mvc.perform(
                            patch("/api/v1/agendamentos/" + id + "/conclusao")
                                    .with(login(2))
                                    .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONCLUIDA"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT concluido_por_id FROM agendamento WHERE id=?",
                                Long.class,
                                id))
                .isEqualTo(2);
    }

    @Test
    void notificacoesIdempotentesSomenteDoProprietario() throws Exception {
        consulta();
        for (var e : entregas.reivindicar())
            if (e.consumidor().equals("NOTIFICACAO")) {
                notifications.entregar(e);
                notifications.entregar(e);
                entregas.concluir(e);
            }
        mvc.perform(get("/api/v1/notificacoes/me").with(login(2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        long id = jdbc.queryForObject("SELECT id FROM notificacao WHERE usuario_id=2", Long.class);
        mvc.perform(patch("/api/v1/notificacoes/" + id + "/leitura").with(login(4)).with(csrf()))
                .andExpect(status().isNotFound());
        for (int i = 0; i < 2; i++)
            mvc.perform(
                            patch("/api/v1/notificacoes/" + id + "/leitura")
                                    .with(login(2))
                                    .with(csrf()))
                    .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notificacoes/me?somenteNaoLidas=true").with(login(2)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void outboxRetentativaLeaseEReprocessamento() throws Exception {
        consulta();
        var e = entregaGoogle();
        entregas.falhar(e, false, "google_conexao", 0);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM outbox_entrega WHERE id=?",
                                String.class,
                                e.id()))
                .isEqualTo("PENDENTE");
        jdbc.update(
                "UPDATE outbox_entrega SET proxima_tentativa_em=CURRENT_TIMESTAMP-INTERVAL '1"
                        + " second' WHERE id=?",
                e.id());
        var segunda = entregaGoogle();
        jdbc.update(
                "UPDATE outbox_entrega SET lease_ate=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE"
                        + " id=?",
                segunda.id());
        var recuperada = entregaGoogle();
        assertThat(recuperada.dono()).isNotEqualTo(segunda.dono());
        entregas.concluir(segunda);
        assertThat(entregas.vigente(recuperada)).isTrue();
        entregas.falhar(recuperada, true, "erro_permanente", 0);
        mvc.perform(
                        post("/api/v1/admin/outbox/" + e.id() + "/reprocessamento")
                                .with(login(3))
                                .with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(
                        post("/api/v1/admin/outbox/" + e.id() + "/reprocessamento")
                                .with(login(1))
                                .with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    void doisPacientesMesmoHorarioSomenteUmConfirma() throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = new ArrayList<Future<Integer>>();
            for (int id : List.of(3, 4))
                results.add(
                        executor.submit(
                                () -> {
                                    barrier.await(10, TimeUnit.SECONDS);
                                    return criar(id, 1, "2026-12-07T09:00:00-03:00")
                                            .andReturn()
                                            .getResponse()
                                            .getStatus();
                                }));
            assertThat(
                            List.of(
                                    results.get(0).get(30, TimeUnit.SECONDS),
                                    results.get(1).get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agendamento", Long.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class))
                .isEqualTo(1);
    }

    @Test
    void constraintPacienteEntreMedicos() throws Exception {
        consulta();
        criar(3, 2, "2026-12-07T09:00:00-03:00").andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class))
                .isEqualTo(1);
    }

    @Test
    void agendaPreservaConsultasEBloqueioRecusaConflito() throws Exception {
        consulta();
        mvc.perform(
                        put("/api/v1/medicos/1/agenda")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"janelas\":[]}"))
                .andExpect(status().isOk());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM agendamento WHERE status='AGENDADA'",
                                Long.class))
                .isEqualTo(1);
        mvc.perform(
                        post("/api/v1/medicos/1/bloqueios")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        "{\"inicio\":\"2026-12-07T09:00:00-03:00\",\"fim\":\"2026-12-07T10:00:00-03:00\",\"motivo\":\"Indisponivel\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void googleOpcionalSemConexaoNaoChamaApi() throws Exception {
        consulta();
        sync.sincronizar(entregaGoogle());
        verifyNoInteractions(google);
        mvc.perform(get("/api/v1/integracoes/google-agenda/status").with(login(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conectado").value(false));
    }

    @Test
    void googleEnviaDatasComSegundosNaCriacaoENoReagendamento() throws Exception {
        conectado();
        long id = consulta();
        var entrega = entregaGoogle();
        var criado = org.mockito.ArgumentCaptor.forClass(Map.class);

        sync.sincronizar(entrega);

        verify(google).criar(anyString(), criado.capture());
        assertThat(criado.getValue().get("start"))
                .isEqualTo(Map.of("dateTime", "2026-12-07T12:00:00Z", "timeZone", "America/Sao_Paulo"));
        assertThat(criado.getValue().get("end"))
                .isEqualTo(Map.of("dateTime", "2026-12-07T12:30:00Z", "timeZone", "America/Sao_Paulo"));
        entregas.concluir(entrega);

        var vinculo = calendar.vinculo(id);
        when(google.evento(anyString(), eq(vinculo.eventoId())))
                .thenReturn(
                        Map.of(
                                "etag", "etag-ficticio",
                                "extendedProperties", Map.of("private", Map.of("agendaSa", vinculo.eventoId()))));
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/reagendamento")
                                .with(login(3))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"inicio\":\"2026-12-07T10:30:00-03:00\"}"))
                .andExpect(status().isOk());

        sync.sincronizar(entregaGoogle());

        var atualizado = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(google).atualizar(anyString(), eq(vinculo.eventoId()), eq("etag-ficticio"), atualizado.capture());
        assertThat(atualizado.getValue())
                .isEqualTo(
                        Map.of(
                                "start", Map.of("dateTime", "2026-12-07T13:30:00Z", "timeZone", "America/Sao_Paulo"),
                                "end", Map.of("dateTime", "2026-12-07T14:00:00Z", "timeZone", "America/Sao_Paulo")));
    }

    @Test
    void googleResultadoDesconhecidoNaoDuplica() throws Exception {
        conectado();
        consulta();
        var e = entregaGoogle();
        doThrow(new GoogleFalha("google_conexao", false)).when(google).criar(anyString(), anyMap());
        assertThatThrownBy(() -> sync.sincronizar(e)).isInstanceOf(GoogleFalha.class);
        var v = calendar.vinculo(e.consultaId());
        when(google.evento(anyString(), eq(v.eventoId())))
                .thenReturn(
                        Map.of(
                                "id",
                                v.eventoId(),
                                "extendedProperties",
                                Map.of("private", Map.of("agendaSa", v.eventoId()))));
        sync.sincronizar(e);
        verify(google, times(1)).criar(anyString(), anyMap());
        verify(google).atualizar(anyString(), eq(v.eventoId()), any(), anyMap());
    }

    @Test
    void cancelamentoAntesDoWorkerNaoCriaEvento() throws Exception {
        conectado();
        long id = consulta();
        jdbc.update(
                "UPDATE agendamento SET"
                    + " status='CANCELADA',cancelado_em=CURRENT_TIMESTAMP,cancelado_por_id=1,motivo_cancelamento='Solicitado',versao=versao+1"
                    + " WHERE id=?",
                id);
        sync.sincronizar(entregaGoogle());
        verifyNoInteractions(google);
    }

    @Test
    void eventoApagadoRecriadoECancelado() throws Exception {
        conectado();
        long id = consulta();
        var e = entregaGoogle();
        sync.sincronizar(e);
        var primeiro = calendar.vinculo(id);
        jdbc.update(
                "UPDATE agendamento SET versao=versao+1,inicio=inicio+INTERVAL '1"
                        + " hour',fim=fim+INTERVAL '1 hour' WHERE id=?",
                id);
        sync.sincronizar(e);
        var segundo = calendar.vinculo(id);
        assertThat(segundo.eventoId()).isNotEqualTo(primeiro.eventoId());
        jdbc.update(
                "UPDATE agendamento SET"
                    + " status='CANCELADA',cancelado_em=CURRENT_TIMESTAMP,cancelado_por_id=1,motivo_cancelamento='Solicitado',versao=versao+1"
                    + " WHERE id=?",
                id);
        when(google.evento(anyString(), eq(segundo.eventoId())))
                .thenReturn(
                        Map.of(
                                "extendedProperties",
                                Map.of("private", Map.of("agendaSa", segundo.eventoId()))));
        sync.sincronizar(e);
        verify(google).excluir(anyString(), eq(segundo.eventoId()), any());
    }

    @Test
    void eventoSemMarcaNaoPodeSerAlterado() throws Exception {
        conectado();
        consulta();
        var e = entregaGoogle();
        var v = calendar.garantirVinculo(e.consultaId(), 3);
        when(google.evento(anyString(), eq(v.eventoId()))).thenReturn(Map.of("id", v.eventoId()));
        assertThatThrownBy(() -> sync.sincronizar(e)).isInstanceOf(GoogleFalha.class);
        verify(google, never()).atualizar(anyString(), anyString(), any(), anyMap());
        verify(google, never()).excluir(anyString(), anyString(), any());
    }

    @Test
    void revogacaoNaoCancelaConsulta() throws Exception {
        conectado();
        consulta();
        when(google.renovar(anyString())).thenThrow(new GoogleFalha("reconexao_necessaria", true));
        assertThatThrownBy(() -> sync.sincronizar(entregaGoogle())).isInstanceOf(GoogleFalha.class);
        assertThat(calendar.conexao(3).requerReconexao()).isTrue();
        assertThat(calendar.conexao(3).refresh()).isNull();
        assertThat(jdbc.queryForObject("SELECT status FROM agendamento", String.class))
                .isEqualTo("AGENDADA");
    }

    @Test
    void desconexaoPreservaSessaoEEventos() throws Exception {
        conectado();
        consulta();
        var e = entregaGoogle();
        sync.sincronizar(e);
        mvc.perform(delete("/api/v1/integracoes/google-agenda").with(login(3)).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(calendar.conexao(3).refresh()).isNull();
        verify(google).revogar("fake-refresh");
        assertThat(calendar.vinculo(e.consultaId())).isNotNull();
        reset(google);
        sync.sincronizar(e);
        verifyNoInteractions(google);
        mvc.perform(get("/api/v1/auth/me").with(login(3))).andExpect(status().isOk());
    }

    @Test
    void consentimentoSeparadoStateEPermissoes() throws Exception {
        var session = new MockHttpSession();
        var response =
                mvc.perform(
                                get("/api/v1/integracoes/google-agenda/conectar")
                                        .session(session)
                                        .with(login(3)))
                        .andExpect(status().isFound())
                        .andReturn()
                        .getResponse();
        assertThat(response.getRedirectedUrl())
                .contains("access_type=offline", "code_challenge_method=S256")
                .doesNotContain("oauth2/authorization/google");
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback?state=errado&code=fake")
                                .session(session)
                                .with(login(3)))
                .andExpect(status().isFound())
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "consentimento_invalido")));
        verifyNoInteractions(google);
        mvc.perform(post("/api/v1/integracoes/google-agenda/reprocessamento").with(login(3)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/integracoes/google-agenda/status").with(login(2)))
                .andExpect(status().isForbidden());
    }

    Map<String, String> iniciarConsentimento(MockHttpSession session) throws Exception {
        String uri =
                mvc.perform(
                                get("/api/v1/integracoes/google-agenda/conectar")
                                        .session(session)
                                        .with(login(3)))
                        .andExpect(status().isFound())
                        .andReturn()
                        .getResponse()
                        .getRedirectedUrl();
        return org.springframework.web.util.UriComponentsBuilder.fromUriString(uri)
                .build()
                .getQueryParams()
                .toSingleValueMap();
    }

    String idToken(String subject, String nonce, boolean assinaturaValida) throws Exception {
        var generator = java.security.KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var keys = generator.generateKeyPair();
        var decoder =
                org.springframework.security.oauth2.jwt.NimbusJwtDecoder.withPublicKey(
                                (java.security.interfaces.RSAPublicKey) keys.getPublic())
                        .build();
        decoder.setJwtValidator(
                org.springframework.security.oauth2.jwt.JwtValidators.createDefaultWithIssuer(
                        "https://accounts.google.com"));
        org.springframework.test.util.ReflectionTestUtils.setField(oauth, "decoder", decoder);
        var claims =
                new com.nimbusds.jwt.JWTClaimsSet.Builder()
                        .issuer("https://accounts.google.com")
                        .subject(subject)
                        .audience("test")
                        .issueTime(new Date())
                        .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                        .claim("nonce", nonce)
                        .build();
        var jwt =
                new com.nimbusds.jwt.SignedJWT(
                        new com.nimbusds.jose.JWSHeader(com.nimbusds.jose.JWSAlgorithm.RS256),
                        claims);
        var signing = assinaturaValida ? keys : generator.generateKeyPair();
        jwt.sign(new com.nimbusds.jose.crypto.RSASSASigner(signing.getPrivate()));
        return jwt.serialize();
    }

    @Test
    void consentimentoValidaIdTokenAssinadoEStateUsoUnico() throws Exception {
        var session = new MockHttpSession();
        var params = iniciarConsentimento(session);
        when(google.trocarCodigo(eq("code"), anyString()))
                .thenReturn(
                        Map.of(
                                "id_token",
                                idToken("sub3", params.get("nonce"), true),
                                "scope",
                                CalendarOAuthService.SCOPE,
                                "refresh_token",
                                "offline"));
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", params.get("state"))
                                .param("code", "code")
                                .session(session)
                                .with(login(3)))
                .andExpect(status().isFound())
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "google_agenda=conectado")));
        var c = calendar.conexao(3);
        assertThat(c.conectado()).isTrue();
        assertThat(c.refresh()).doesNotContain("offline");
        assertThat(crypto.decrypt(3, c.refresh())).isEqualTo("offline");
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", params.get("state"))
                                .param("code", "code")
                                .session(session)
                                .with(login(3)))
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "consentimento_invalido")));
        verify(google, times(1)).trocarCodigo(anyString(), anyString());
    }

    @Test
    void consentimentoRecusaOutraContaGoogle() throws Exception {
        var session = new MockHttpSession();
        var p = iniciarConsentimento(session);
        when(google.trocarCodigo(anyString(), anyString()))
                .thenReturn(
                        Map.of(
                                "id_token",
                                idToken("outra-conta", p.get("nonce"), true),
                                "scope",
                                CalendarOAuthService.SCOPE,
                                "refresh_token",
                                "offline"));
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", p.get("state"))
                                .param("code", "code")
                                .session(session)
                                .with(login(3)))
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "conta_google_diferente")));
        assertThat(calendar.conexao(3)).isNull();
    }

    @Test
    void consentimentoRecusaAssinaturaInvalida() throws Exception {
        var session = new MockHttpSession();
        var p = iniciarConsentimento(session);
        when(google.trocarCodigo(anyString(), anyString()))
                .thenReturn(
                        Map.of(
                                "id_token",
                                idToken("sub3", p.get("nonce"), false),
                                "scope",
                                CalendarOAuthService.SCOPE,
                                "refresh_token",
                                "offline"));
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", p.get("state"))
                                .param("code", "code")
                                .session(session)
                                .with(login(3)))
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "identidade_invalida")));
        assertThat(calendar.conexao(3)).isNull();
    }

    @Test
    void consentimentoSemRefreshNaoConecta() throws Exception {
        var session = new MockHttpSession();
        var p = iniciarConsentimento(session);
        when(google.trocarCodigo(anyString(), anyString()))
                .thenReturn(
                        Map.of(
                                "id_token",
                                idToken("sub3", p.get("nonce"), true),
                                "scope",
                                CalendarOAuthService.SCOPE));
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", p.get("state"))
                                .param("code", "code")
                                .session(session)
                                .with(login(3)))
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "reconexao_necessaria")));
        assertThat(calendar.conexao(3)).isNull();
    }

    @Test
    void cancelamentoConsentimentoMantemSessao() throws Exception {
        var session = new MockHttpSession();
        var p = iniciarConsentimento(session);
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", p.get("state"))
                                .param("error", "access_denied")
                                .session(session)
                                .with(login(3)))
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "consentimento_cancelado")));
        verifyNoInteractions(google);
        mvc.perform(get("/api/v1/auth/me").with(login(3))).andExpect(status().isOk());
    }

    @Test
    void desconexaoInvalidaConsentimentoPendenteMesmoSemConexaoPrevia() throws Exception {
        var session = new MockHttpSession();
        var p = iniciarConsentimento(session);
        mvc.perform(delete("/api/v1/integracoes/google-agenda").with(login(3)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(
                        get("/api/v1/integracoes/google-agenda/callback")
                                .param("state", p.get("state"))
                                .param("code", "code")
                                .session(session)
                                .with(login(3)))
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "consentimento_invalido")));
        verifyNoInteractions(google);
    }

    @Test
    void outboxRollbackAtomicoEConsumidoresIndependentes() throws Exception {
        long id = consulta();
        long count = jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class);
        assertThatThrownBy(
                        () ->
                                new org.springframework.transaction.support.TransactionTemplate(
                                                transactions)
                                        .execute(
                                                s -> {
                                                    outbox.registrar(
                                                            id, 1, "CONSULTA_REAGENDADA", 1L);
                                                    throw new IllegalStateException("rollback");
                                                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class))
                .isEqualTo(count);
        var claimed = entregas.reivindicar();
        for (var e : claimed)
            if (e.consumidor().equals("NOTIFICACAO")) entregas.concluir(e);
            else entregas.falhar(e, true, "google_403", 0);
        assertThat(jdbc.queryForList("SELECT status FROM outbox_entrega", String.class))
                .containsExactlyInAnyOrder("CONCLUIDA", "FALHA");
    }

    @Test
    void workersConcorrentesNaoReivindicamMesmaEntrega() throws Exception {
        consulta();
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var one =
                    executor.submit(
                            () -> {
                                barrier.await();
                                return entregas.reivindicar();
                            });
            var two =
                    executor.submit(
                            () -> {
                                barrier.await();
                                return entregas.reivindicar();
                            });
            var ids = new HashSet<Long>();
            var total = new ArrayList<Entrega>();
            total.addAll(one.get(20, TimeUnit.SECONDS));
            total.addAll(two.get(20, TimeUnit.SECONDS));
            total.forEach(e -> assertThat(ids.add(e.id())).isTrue());
            assertThat(total).hasSize(2);
        }
    }

    @Test
    void reprocessamentoGoogleSomenteProprietario() throws Exception {
        conectado();
        consulta();
        var e = entregaGoogle();
        entregas.falhar(e, true, "google_403", 0);
        calendar.conectar(4, "sub4", "test", crypto.encrypt(4, "refresh4"));
        mvc.perform(
                        post("/api/v1/integracoes/google-agenda/reprocessamento")
                                .with(login(4))
                                .with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM outbox_entrega WHERE id=?",
                                String.class,
                                e.id()))
                .isEqualTo("FALHA");
        mvc.perform(
                        post("/api/v1/integracoes/google-agenda/reprocessamento")
                                .with(login(3))
                                .with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM outbox_entrega WHERE id=?",
                                String.class,
                                e.id()))
                .isEqualTo("PENDENTE");
    }

    @Test
    void semBackfillAposConexao() throws Exception {
        consulta();
        calendar.conectar(3, "sub3", "test", crypto.encrypt(3, "refresh"));
        sync.sincronizar(entregaGoogle());
        verifyNoInteractions(google);
    }

    @Test
    void reagendamentosSimultaneosSerializamVersoes() throws Exception {
        long id = consulta();
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = new ArrayList<Future<Integer>>();
            for (String hora : List.of("10:00", "11:00"))
                results.add(
                        executor.submit(
                                () -> {
                                    barrier.await();
                                    return mvc.perform(
                                                    patch(
                                                                    "/api/v1/agendamentos/"
                                                                            + id
                                                                            + "/reagendamento")
                                                            .with(login(1))
                                                            .with(csrf())
                                                            .contentType("application/json")
                                                            .content(
                                                                    "{\"inicio\":\"2026-12-07T"
                                                                            + hora
                                                                            + ":00-03:00\"}"))
                                            .andReturn()
                                            .getResponse()
                                            .getStatus();
                                }));
            assertThat(
                            List.of(
                                    results.get(0).get(20, TimeUnit.SECONDS),
                                    results.get(1).get(20, TimeUnit.SECONDS)))
                    .containsOnly(200);
        }
        assertThat(jdbc.queryForObject("SELECT versao FROM agendamento WHERE id=?", Long.class, id))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class))
                .isEqualTo(3);
    }

    @Test
    void cancelamentoEReagendamentoConcorrentesPreservamEstado() throws Exception {
        long id = consulta();
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var cancel =
                    executor.submit(
                            () -> {
                                barrier.await();
                                return mvc.perform(
                                                patch(
                                                                "/api/v1/agendamentos/"
                                                                        + id
                                                                        + "/cancelamento")
                                                        .with(login(1))
                                                        .with(csrf())
                                                        .contentType("application/json")
                                                        .content("{\"motivo\":\"Solicitado\"}"))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            var move =
                    executor.submit(
                            () -> {
                                barrier.await();
                                return mvc.perform(
                                                patch(
                                                                "/api/v1/agendamentos/"
                                                                        + id
                                                                        + "/reagendamento")
                                                        .with(login(1))
                                                        .with(csrf())
                                                        .contentType("application/json")
                                                        .content(
                                                                "{\"inicio\":\"2026-12-07T10:00:00-03:00\"}"))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            assertThat(cancel.get(20, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(move.get(20, TimeUnit.SECONDS)).isIn(200, 422);
        }
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM agendamento WHERE id=?", String.class, id))
                .isEqualTo("CANCELADA");
    }

    @Test
    void bloqueioEAgendamentoConcorrentesNaoSeSobrepoem() throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var book =
                    executor.submit(
                            () -> {
                                barrier.await();
                                return criar(3, 1, "2026-12-07T09:00:00-03:00")
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            var block =
                    executor.submit(
                            () -> {
                                barrier.await();
                                return mvc.perform(
                                                post("/api/v1/medicos/1/bloqueios")
                                                        .with(login(1))
                                                        .with(csrf())
                                                        .contentType("application/json")
                                                        .content(
                                                                "{\"inicio\":\"2026-12-07T09:00:00-03:00\",\"fim\":\"2026-12-07T10:00:00-03:00\",\"motivo\":\"Indisponivel\"}"))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            assertThat(List.of(book.get(20, TimeUnit.SECONDS), block.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void lembreteDeduplicadoEObsoletoDescartado() throws Exception {
        long id = consulta();
        jdbc.update(
                "UPDATE agendamento SET inicio=CURRENT_TIMESTAMP+INTERVAL '12"
                        + " hours',fim=CURRENT_TIMESTAMP+INTERVAL '13 hours' WHERE id=?",
                id);
        notifications.lembretes();
        notifications.lembretes();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM outbox_evento WHERE tipo='LEMBRETE'",
                                Long.class))
                .isEqualTo(1);
        for (var e : entregas.reivindicar()) entregas.concluir(e);
        jdbc.update("UPDATE agendamento SET versao=versao+1 WHERE id=?", id);
        for (var e : entregas.reivindicar()) {
            notifications.entregar(e);
            entregas.concluir(e);
        }
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM notificacao WHERE tipo='LEMBRETE'",
                                Long.class))
                .isZero();
    }

    @Test
    void atualizacaoV7PreservaIdsEVinculos() throws Exception {
        String schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        var source = PG.getPostgresDatabase();
        org.flywaydb.core.Flyway.configure()
                .dataSource(source)
                .schemas(schema)
                .defaultSchema(schema)
                .target("7")
                .load()
                .migrate();
        jdbc.execute(
                "INSERT INTO "
                        + schema
                        + ".usuario(id,nome,email,perfil)"
                        + " VALUES(700,'Legado','legado@example.com','PACIENTE')");
        jdbc.execute(
                "INSERT INTO "
                        + schema
                        + ".medico(id,nome,crm,uf_crm,especialidade) VALUES(701,'Legado"
                        + " profissional','L700','SC','Geral')");
        jdbc.execute(
                "INSERT INTO "
                        + schema
                        + ".agendamento(id,paciente_id,medico_id,criado_por_id,inicio,fim)"
                        + " VALUES(702,700,701,700,'2026-12-07T09:00Z','2026-12-07T09:30Z')");
        org.flywaydb.core.Flyway.configure()
                .dataSource(source)
                .schemas(schema)
                .defaultSchema(schema)
                .load()
                .migrate();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT paciente_id FROM " + schema + ".agendamento WHERE id=702",
                                Long.class))
                .isEqualTo(700);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT nome FROM " + schema + ".medico WHERE id=701",
                                String.class))
                .isEqualTo("Legado profissional");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM " + schema + ".outbox_evento", Long.class))
                .isZero();
    }

    @Test
    void workerExecutaConsumidoresSemDependerDoGoogle() throws Exception {
        consulta();
        new OutboxWorker(entregas, notifications, sync).processar();
        assertThat(jdbc.queryForList("SELECT status FROM outbox_entrega", String.class))
                .containsOnly("CONCLUIDA");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notificacao", Long.class))
                .isEqualTo(1);
        verifyNoInteractions(google);
    }

    @Test
    void motivoReagendamentoProtegidoAteNotificacaoInterna() throws Exception {
        long id = consulta();
        for (var e : entregas.reivindicar()) entregas.concluir(e);
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/reagendamento")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        "{\"inicio\":\"2026-12-07T10:00:00-03:00\",\"motivo\":\"Ajuste"
                                            + " solicitado\"}"))
                .andExpect(status().isOk());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT motivo_criptografado FROM outbox_evento WHERE"
                                        + " tipo='CONSULTA_REAGENDADA'",
                                String.class))
                .doesNotContain("Ajuste solicitado");
        new OutboxWorker(entregas, notifications, sync).processar();
        assertThat(jdbc.queryForList("SELECT mensagem FROM notificacao", String.class))
                .allMatch(m -> m.contains("Ajuste solicitado"));
    }

    @Test
    void vinculaMedicoExistenteSemDuplicarUsuario() throws Exception {
        jdbc.update(
                "INSERT INTO usuario(id,nome,email,perfil) VALUES(6,'Medico"
                        + " existente','existente@example.com','MEDICO')");
        mvc.perform(
                        post("/api/v1/medicos")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        "{\"usuarioId\":6,\"crm\":\"300\",\"ufCrm\":\"SC\",\"especialidade\":\"Geral\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuarioId").value(6));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario", Long.class)).isEqualTo(6);
        mvc.perform(
                        post("/api/v1/medicos")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        "{\"usuarioId\":6,\"crm\":\"400\",\"ufCrm\":\"SC\",\"especialidade\":\"Geral\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void validaJanelasESobreposicao() throws Exception {
        for (String janela :
                List.of(
                        "{\"diaSemana\":0,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\",\"duracaoMinutos\":30}",
                        "{\"diaSemana\":1,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\",\"duracaoMinutos\":29}"))
            mvc.perform(
                            put("/api/v1/medicos/1/agenda")
                                    .with(login(1))
                                    .with(csrf())
                                    .contentType("application/json")
                                    .content("{\"janelas\":[" + janela + "]}"))
                    .andExpect(status().isBadRequest());
        mvc.perform(
                        put("/api/v1/medicos/1/agenda")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content(
                                        """
{"janelas":[{"diaSemana":1,"horaInicio":"09:00","horaFim":"11:00","duracaoMinutos":30},
{"diaSemana":1,"horaInicio":"10:00","horaFim":"12:00","duracaoMinutos":30}]}
"""))
                .andExpect(status().isUnprocessableContent());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM agenda_medico WHERE medico_id=1 AND ativo",
                                Long.class))
                .isEqualTo(1);
    }

    @Test
    void medicoNaoAlteraConsultaAlheiaEInativacaoPreservaHistorico() throws Exception {
        long id = consulta();
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/cancelamento")
                                .with(login(5))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"motivo\":\"Solicitado\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(
                        patch("/api/v1/medicos/1")
                                .with(login(1))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"ativo\":false}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/medicos/1/horarios-disponiveis?data=2026-12-07").with(login(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM agendamento WHERE id=?", String.class, id))
                .isEqualTo("AGENDADA");
    }

    @Test
    void pacienteNoLimiteExatoDe24HorasPodeCancelar() throws Exception {
        long id = consulta();
        jdbc.update(
                "UPDATE agendamento SET"
                    + " inicio='2026-12-02T09:00:00-03:00',fim='2026-12-02T09:30:00-03:00' WHERE"
                    + " id=?",
                id);
        mvc.perform(
                        patch("/api/v1/agendamentos/" + id + "/cancelamento")
                                .with(login(3))
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"motivo\":\"Solicitado\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void limiteDeTentativasTerminaEntregaSemApagarEvento() throws Exception {
        consulta();
        jdbc.update("UPDATE outbox_entrega SET tentativas=9 WHERE consumidor='GOOGLE_AGENDA'");
        var e = entregaGoogle();
        assertThat(e.tentativas()).isEqualTo(10);
        entregas.falhar(e, false, "google_conexao", 0);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM outbox_entrega WHERE id=?",
                                String.class,
                                e.id()))
                .isEqualTo("FALHA");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_evento", Long.class))
                .isEqualTo(1);
    }
}
