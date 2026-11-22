package com.agendaSa.agendas;

import com.agendaSa.agendas.dto.*;
import com.agendaSa.agendas.service.AgendaService;
import com.agendaSa.medicos.dto.MedicoRequest;
import com.agendaSa.medicos.service.MedicoService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Opt-in: usa PostgreSQL local de demonstração; as alterações de cada teste sofrem rollback. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@EnabledIfEnvironmentVariable(named = "AGENDA_INTEGRATION_TESTS", matches = "true")
@Transactional
@WithMockUser(roles = "ADMIN")
class AgendaIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired MedicoService medicos;
    @Autowired AgendaService agenda;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired com.agendaSa.medicos.repository.MedicoRepository medicoRepository;
    long id;
    LocalDate dia;

    @BeforeEach void preparar() {
        String chave = UUID.randomUUID().toString();
        id = medicos.cadastrar(new MedicoRequest("Teste agenda", chave + "@example.com",
                chave.substring(0,20), "SC", "Clínica")).id();
        dia = LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(7);
    }
    String rota(String caminho) { return "/api/v1/medicos/" + id + caminho; }
    String janela(String inicio, String fim, int duracao) {
        return "{\"diaSemana\":" + dia.getDayOfWeek().getValue() + ",\"horaInicio\":\"" + inicio
                + "\",\"horaFim\":\"" + fim + "\",\"duracaoMinutos\":" + duracao + "}";
    }
    void definirAgenda() throws Exception {
        mvc.perform(put(rota("/agenda")).contentType("application/json")
                .content("{\"janelas\":[" + janela("08:00", "12:00", 30) + "]}")).andExpect(status().isOk());
        em.flush();
    }
    OffsetDateTime hora(int h, int min) { return dia.atTime(h,min).atZone(ZoneId.of("America/Sao_Paulo")).toOffsetDateTime(); }
    String bloqueio(int h, int m, int hf, int mf) {
        return "{\"inicio\":\"" + hora(h,m) + "\",\"fim\":\"" + hora(hf,mf) + "\",\"motivo\":\"Reunião\"}";
    }

    @Test void substituiEReutilizaJanelaSemViolarUnicidade() throws Exception {
        definirAgenda();
        Long janelaId = jdbc.queryForObject("select id from agenda_medico where medico_id = ?", Long.class, id);
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.janelas").isEmpty());
        em.flush(); em.clear();
        definirAgenda();
        assertEquals(janelaId, jdbc.queryForObject("select id from agenda_medico where medico_id = ?", Long.class, id));
        mvc.perform(get(rota("/agenda"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.janelas[0].horaInicio").value("08:00:00"))
                .andExpect(jsonPath("$.janelas[0].horaFim").value("12:00:00"));
    }

    @Test void recusaSobreposicaoSemAlterarAgendaAnterior() throws Exception {
        definirAgenda();
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":["
                + janela("08:00", "10:00", 30) + "," + janela("09:00", "11:00", 30) + "]}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get(rota("/agenda"))).andExpect(jsonPath("$.janelas[0].horaFim").value("12:00:00"));
    }

    @Test void validaDuracaoHoraEElementosNulos() throws Exception {
        mvc.perform(put(rota("/agenda")).contentType("application/json")
                .content("{\"janelas\":[" + janela("08:00", "12:00", 29) + "]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros").isArray());
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[null]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(rota("/agenda")).contentType("application/json")
                .content("{\"janelas\":[" + janela("25:00", "12:00", 30) + "]}"))
                .andExpect(status().isBadRequest());
    }

    @Test void bloqueioRetiraHorarioEExclusaoLogicaLiberaDeNovo() throws Exception {
        definirAgenda();
        long bloqueioId = agenda.criarBloqueio(id, new BloqueioAgendaRequest(hora(9,0), hora(10,0), "Reunião")).id();
        em.flush();
        mvc.perform(get(rota("/bloqueios"))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(6));
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete(rota("/bloqueios/" + bloqueioId))).andExpect(status().isNoContent());
            em.flush();
        }
        mvc.perform(get(rota("/bloqueios"))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString()))
                .andExpect(jsonPath("$.length()").value(8));
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select ativo from bloqueio_agenda where id = ?",Boolean.class,bloqueioId));
    }

    @Test void consultaAgendadaImpedeBloqueioESeuCancelamentoLiberaHorario() throws Exception {
        definirAgenda();
        // Dados de demonstração: usuário 2 é paciente; usuário 1 é administrador.
        Long consultaId = jdbc.queryForObject("""
                insert into agendamento (paciente_id, medico_id, criado_por_id, inicio, fim)
                values (2, ?, 1, ?, ?) returning id
                """, Long.class, id, hora(9,0), hora(9,30));
        mvc.perform(post(rota("/bloqueios")).contentType("application/json").content(bloqueio(9,0,10,0)))
                .andExpect(status().isConflict());
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString()))
                .andExpect(jsonPath("$.length()").value(7));
        // O limite adjacente é permitido, apesar da consulta 09:00–09:30.
        mvc.perform(post(rota("/bloqueios")).contentType("application/json").content(bloqueio(9,30,10,0)))
                .andExpect(status().isCreated());
        jdbc.update("update agendamento set status='CANCELADA', cancelado_em=current_timestamp, cancelado_por_id=1, motivo_cancelamento='Teste' where id=?",consultaId);
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString()))
                .andExpect(jsonPath("$.length()").value(7));
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[]}"))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("select count(*) from agendamento where id=?",Integer.class,consultaId));
    }

    @Test void medicoInativoFicaSemHorariosERecusaEscrita() throws Exception {
        definirAgenda();
        jdbc.update("update medico set ativo=false where id=?",id); em.clear();
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[]}"))
                .andExpect(status().isConflict());
        mvc.perform(post(rota("/bloqueios")).contentType("application/json").content(bloqueio(9,0,10,0)))
                .andExpect(status().isConflict());
    }

    @Test void datasParametrosRecursosECamposExtras() throws Exception {
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.minusYears(1).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(rota("/horarios-disponiveis"))).andExpect(status().isBadRequest());
        mvc.perform(get(rota("/horarios-disponiveis")).param("data","invalida")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/medicos/9223372036854775807/agenda")).andExpect(status().isNotFound());
        mvc.perform(delete(rota("/bloqueios/9223372036854775807"))).andExpect(status().isNotFound());
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[],\"ativo\":true}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(rota("/bloqueios")).contentType("application/json").content(bloqueio(10,0,9,0)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test @WithMockUser(roles = "PACIENTE")
    void pacienteLeAgendaEDisponibilidadeMasNaoEscreveNemVeMotivosDeBloqueios() throws Exception {
        mvc.perform(get(rota("/agenda"))).andExpect(status().isOk());
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString())).andExpect(status().isOk());
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[]}")).andExpect(status().isForbidden());
        mvc.perform(get(rota("/bloqueios"))).andExpect(status().isForbidden());
        mvc.perform(post(rota("/bloqueios")).contentType("application/json").content(bloqueio(9,0,10,0))).andExpect(status().isForbidden());
        mvc.perform(delete(rota("/bloqueios/1"))).andExpect(status().isForbidden());
    }

    @Test @WithMockUser(roles = "MEDICO")
    void medicoTambemNaoAdministraAgenda() throws Exception {
        mvc.perform(get(rota("/agenda"))).andExpect(status().isOk());
        mvc.perform(put(rota("/agenda")).contentType("application/json").content("{\"janelas\":[]}")).andExpect(status().isForbidden());
        mvc.perform(get(rota("/bloqueios"))).andExpect(status().isForbidden());
    }

    @Test @WithAnonymousUser
    void semTokenRecebe401() throws Exception {
        mvc.perform(get(rota("/agenda"))).andExpect(status().isUnauthorized());
        mvc.perform(get(rota("/horarios-disponiveis")).param("data",dia.toString())).andExpect(status().isUnauthorized());
    }

    @Test void disponibilidadeRespondeEmMenosDeTresSegundos() throws Exception {
        definirAgenda();
        assertTimeout(Duration.ofSeconds(3), () -> mvc.perform(get(rota("/horarios-disponiveis"))
                .param("data",dia.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8)));
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void alteracoesSimultaneasEsperamLockEPreservamSubstituicaoCompleta() throws Exception {
        // Este caso precisa de commits reais para que as duas conexões enxerguem o mesmo médico.
        Long usuarioId = jdbc.queryForObject("select usuario_id from medico where id=?",Long.class,id);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var bloqueado = new java.util.concurrent.CountDownLatch(1);
        var liberar = new java.util.concurrent.CountDownLatch(1);
        var segundoIniciou = new java.util.concurrent.CountDownLatch(1);
        var transacao = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        var primeira = new AgendaMedicoRequest(List.of(new AgendaItemRequest((short)1,LocalTime.of(8,0),LocalTime.of(10,0),(short)30)));
        var segunda = new AgendaMedicoRequest(List.of(new AgendaItemRequest((short)2,LocalTime.of(14,0),LocalTime.of(16,0),(short)60)));
        try {
            var a = executor.submit(() -> transacao.executeWithoutResult(status -> {
                medicoRepository.buscarPorIdComBloqueio(id).orElseThrow();
                agenda.substituir(id, primeira);
                bloqueado.countDown();
                try {
                    if (!liberar.await(5,java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Espera excedida");
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(bloqueado.await(5,java.util.concurrent.TimeUnit.SECONDS));
            var b = executor.submit(() -> { segundoIniciou.countDown(); return agenda.substituir(id, segunda); });
            assertTrue(segundoIniciou.await(5,java.util.concurrent.TimeUnit.SECONDS));
            assertThrows(java.util.concurrent.TimeoutException.class, () -> b.get(200,java.util.concurrent.TimeUnit.MILLISECONDS));
            liberar.countDown();
            a.get(5,java.util.concurrent.TimeUnit.SECONDS);
            b.get(5,java.util.concurrent.TimeUnit.SECONDS);
            var finalizada = agenda.consultar(id);
            assertEquals(1,finalizada.janelas().size());
            assertEquals((short)2,finalizada.janelas().getFirst().diaSemana());
        } finally {
            liberar.countDown();
            executor.shutdown();
            if (!executor.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS)) executor.shutdownNow();
            jdbc.update("delete from agenda_medico where medico_id=?",id);
            jdbc.update("delete from medico where id=?",id);
            jdbc.update("delete from usuario where id=?",usuarioId);
        }
    }
}
