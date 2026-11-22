package com.agendaSa.usuarios;

import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.dto.AtualizarUsuarioRequest;
import com.agendaSa.usuarios.dto.CriarUsuarioRequest;
import com.agendaSa.usuarios.exception.EmailDuplicadoException;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import com.agendaSa.usuarios.service.UsuarioService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfSystemProperty(named = "usuario.postgres.tests", matches = "true")
@SpringBootTest(properties = {
        "spring.datasource.url=${test.postgres.url}",
        "spring.datasource.username=${test.postgres.username:postgres}",
        "spring.datasource.password=${test.postgres.password:}",
        "spring.flyway.init-sqls=CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class UsuarioPersistenceTest {
    private static final String SCHEMA = "usuario_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String UPGRADE_SCHEMA = SCHEMA + "_upgrade";
    @Autowired UsuarioService service;
    @Autowired UsuarioRepository repository;
    @Autowired DataSource dataSource;
    @Autowired MockMvc mvc;

    @DynamicPropertySource
    static void schemaIsolado(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterAll
    static void removerSchemasDeTeste(@Autowired DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS " + UPGRADE_SCHEMA + " CASCADE");
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @ParameterizedTest
    @EnumSource(Perfil.class)
    void persisteCrudComDatasEPerfilTextual(Perfil perfil) {
        String email = perfil.name().toLowerCase() + "@example.com";
        var criado = service.criar(new CriarUsuarioRequest("Ana", email, perfil, new com.agendaSa.usuarios.dto.DadosPessoaisRequest(switch (perfil) { case ADMIN -> "52998224725"; case MEDICO -> "11144477735"; case PACIENTE -> "12345678909"; }, java.time.LocalDate.of(1990,1,1), null, null)));
        assertThat(criado.criadoEm()).isNotNull();
        assertThat(criado.atualizadoEm()).isNotNull();
        Usuario salvo = repository.findById(criado.id()).orElseThrow();
        assertThat(salvo.getPerfil()).isEqualTo(perfil);

        var atualizado = service.atualizar(criado.id(), new AtualizarUsuarioRequest(
                "Ana Atualizada", email, perfil, true));
        assertThat(atualizado.criadoEm()).isEqualTo(criado.criadoEm());
        assertThat(atualizado.atualizadoEm()).isAfter(criado.atualizadoEm());

        service.desativar(criado.id());
        service.desativar(criado.id());
        assertThat(service.buscar(criado.id()).ativo()).isFalse();
        assertThat(repository.existsById(criado.id())).isTrue();
        assertThatThrownBy(() -> service.criar(new CriarUsuarioRequest("Outra", email, perfil, new com.agendaSa.usuarios.dto.DadosPessoaisRequest("52998224725", java.time.LocalDate.of(1990,1,1), null, null))))
                .isInstanceOf(EmailDuplicadoException.class);

        service.atualizar(criado.id(), new AtualizarUsuarioRequest("Ana", email, perfil, true));
        assertThat(service.buscar(criado.id()).ativo()).isTrue();
    }

    @Test
    void indiceDoBancoRejeitaEmailDuplicadoIgnorandoMaiusculas() {
        service.criar(new CriarUsuarioRequest("Ana", "unico@example.com", Perfil.PACIENTE, new com.agendaSa.usuarios.dto.DadosPessoaisRequest("98765432100", java.time.LocalDate.of(1990,1,1), null, null)));
        Usuario duplicado = new Usuario();
        duplicado.setNome("Outra");
        duplicado.setEmail("UNICO@EXAMPLE.COM");
        duplicado.setPerfil(Perfil.PACIENTE);
        duplicado.setAtivo(true);
        assertThatThrownBy(() -> repository.saveAndFlush(duplicado))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void migracoesConvertemAdminExistenteEPreservamDados() {
        Flyway.configure().dataSource(dataSource).schemas(UPGRADE_SCHEMA).defaultSchema(UPGRADE_SCHEMA)
                .locations("classpath:db/migration").target("1").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String tabela = UPGRADE_SCHEMA + ".usuario";
        jdbc.update("INSERT INTO " + tabela + " (nome, email, senha_hash, perfil) VALUES (?, ?, ?, ?)",
                "Admin Existente", "admin@example.com", "hash-preservado", "ADMIN");
        var antes = jdbc.queryForMap("SELECT id, criado_em FROM " + tabela);

        Flyway.configure().dataSource(dataSource).schemas(UPGRADE_SCHEMA).defaultSchema(UPGRADE_SCHEMA)
                .locations("classpath:db/migration").target("2").load().migrate();
        assertThat(jdbc.queryForObject("SELECT perfil FROM " + tabela, String.class)).isEqualTo("ADMINISTRADOR");
        Flyway.configure().dataSource(dataSource).schemas(UPGRADE_SCHEMA).defaultSchema(UPGRADE_SCHEMA)
                .locations("classpath:db/migration").load().migrate();

        var depois = jdbc.queryForMap("SELECT * FROM " + tabela);
        assertThat(depois.get("perfil")).isEqualTo("ADMIN");
        assertThat(depois.get("id")).isEqualTo(antes.get("id"));
        assertThat(depois.get("criado_em")).isEqualTo(antes.get("criado_em"));
        assertThat(depois).doesNotContainKey("senha_hash");
        assertThat(depois.get("nome")).isEqualTo("Admin Existente");
        assertThatThrownBy(() -> jdbc.update("UPDATE " + tabela + " SET perfil = 'RECEPCIONISTA'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

}
