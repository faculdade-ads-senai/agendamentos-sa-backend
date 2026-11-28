package com.agendaSa;

import com.agendaSa.auth.IdentidadeGoogleServiceTest;
import com.agendaSa.auth.service.*;
import com.agendaSa.convites.service.ConviteService;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
class ApplicationTests {
    // Um PostgreSQL isolado real, sem tocar no banco de desenvolvimento/produção.
    static final EmbeddedPostgres POSTGRES = iniciar();
    static EmbeddedPostgres iniciar() {
        try { return EmbeddedPostgres.builder().setPGStartupWait(java.time.Duration.ofMinutes(3))
                .setServerConfig("shared_buffers", "16MB").setServerConfig("max_connections", "20").start(); }
        catch (Exception ex) { throw new ExceptionInInitializerError(ex); }
    }
    @AfterAll static void encerrarPostgres() throws Exception { POSTGRES.close(); }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        // Testes de autenticação controlam o ciclo do banco; workers são exercitados na suíte de negócio.
        registry.add("app.outbox.enabled", () -> "false");
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
        registry.add("spring.config.import", () -> "");
        registry.add("spring.profiles.active", () -> "test");
        registry.add("app.data.encryption-key", () -> "AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI=");
        registry.add("app.data.key-version", () -> "test1");
        registry.add("app.data.hmac-key", () -> "AwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwM=");
        registry.add("app.master.email", () -> "master@gmail.com");
        registry.add("spring.security.oauth2.client.registration.google.client-id", () -> "test");
        registry.add("spring.security.oauth2.client.registration.google.client-secret", () -> "test");
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired MasterProvisioner master;
    @Autowired UsuarioRepository usuarios;
    @Autowired ConviteService convites;
    @Autowired IdentidadeGoogleService identidades;

    @Test void masterProvisionadoUmaVez() {
        master.run(null); master.run(null);
        assertThat(jdbc.queryForObject("select count(*) from usuario where master", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select perfil from usuario where master", String.class)).isEqualTo("ADMIN");
    }
    @Test void migracaoV12PreservaConviteRevogadoSemInventarAutor() throws Exception {
        jdbc.execute("CREATE DATABASE legacy_audit_test");
        var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(POSTGRES.getJdbcUrl("postgres", "legacy_audit_test"), "postgres", "");
        Flyway.configure().dataSource(source).target("11").load().migrate();
        try (var connection = source.getConnection(); var statement = connection.createStatement()) {
            statement.execute("INSERT INTO usuario(id,nome,email,perfil) VALUES (201,'Administrador ficticio','audit-admin@example.com','ADMIN'),(202,'Paciente ficticio','audit-patient@example.com','PACIENTE')");
            statement.execute("INSERT INTO convite_usuario(id,usuario_id,administrador_id,token_hash,criado_em,expira_em,revogado) VALUES (301,202,201,'" + "c".repeat(64) + "',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP+INTERVAL '1 day',true)");
        }
        Flyway.configure().dataSource(source).load().migrate();
        try (var connection = source.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT id,administrador_id,revogado,revogado_por_id,revogado_em FROM convite_usuario")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getLong("id")).isEqualTo(301);
            assertThat(rows.getLong("administrador_id")).isEqualTo(201);
            assertThat(rows.getBoolean("revogado")).isTrue();
            assertThat(rows.getObject("revogado_por_id")).isNull();
            assertThat(rows.getObject("revogado_em")).isNull();
        }
    }
    @Test void googleSubUnicoNoBanco() {
        jdbc.update("insert into usuario(nome,email,perfil,google_id) values ('A','unique1@gmail.com','PACIENTE','unique-sub')");
        assertThatThrownBy(() -> jdbc.update("insert into usuario(nome,email,perfil,google_id) values ('B','unique2@gmail.com','PACIENTE','unique-sub')"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
    @Test void ativacaoSimultaneaConsomeSomenteUmaVez() throws Exception {
        Usuario usuario = new Usuario(); usuario.setNome("Concorrente"); usuario.setEmail("race@gmail.com");
        usuario.setPerfil(Perfil.PACIENTE); usuario.setAtivo(true);
        usuario = usuarios.saveAndFlush(usuario);
        long adminId = jdbc.queryForObject("select id from usuario where master", Long.class);
        var convite = convites.emitir(usuario.getId(), adminId);
        String token = convite.link().substring(convite.link().lastIndexOf('/') + 1);
        String hash = ConviteService.hash(token);
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> ativar = () -> {
                barrier.await(10, TimeUnit.SECONDS);
                try { identidades.autenticar(IdentidadeGoogleServiceTest.google("race-sub", "race@gmail.com", true), hash); return true; }
                catch (org.springframework.security.oauth2.core.OAuth2AuthenticationException ex) { return false; }
            };
            var a = executor.submit(ativar); var b = executor.submit(ativar);
            assertThat(List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        }
        assertThat(usuarios.findById(usuario.getId()).orElseThrow().getAtivadoEm()).isNotNull();
        assertThat(jdbc.queryForObject("select count(*) from convite_usuario where id=? and utilizado_em is not null", Long.class, convite.id())).isEqualTo(1);
    }
    @Test void migracaoPreservaUsuariosERelacionamentos() throws Exception {
        // Outro banco temporário com a versão anterior ao SSO.
        String schema = "public";
        jdbc.execute("CREATE DATABASE legacy_sso_test");
        var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(POSTGRES.getJdbcUrl("postgres", "legacy_sso_test"), "postgres", "");
        Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target("3").load().migrate();
        try (var connection = source.getConnection(); var stmt = connection.createStatement()) {
            stmt.execute("insert into usuario(id,nome,email,senha_hash,perfil) values (100,'Legado','legacy@gmail.com','hash-legado','RECEPCIONISTA')");
            stmt.execute("insert into medico(id,nome,crm,uf_crm,especialidade) values (100,'Medico','100','SC','Clinica')");
            stmt.execute("insert into agendamento(paciente_id,medico_id,criado_por_id,inicio,fim) values (100,100,100,'2030-01-01T10:00Z','2030-01-01T10:30Z')");
        }
        Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load().migrate();
        try (var connection = source.getConnection(); var stmt = connection.createStatement()) {
            var rs = stmt.executeQuery("select u.perfil,u.ativado_em,a.paciente_id from public.usuario u join public.agendamento a on a.paciente_id=u.id");
            assertThat(rs.next()).isTrue(); assertThat(rs.getString(1)).isEqualTo("ADMIN");
            assertThat(rs.getObject(2)).isNull(); assertThat(rs.getLong(3)).isEqualTo(100);
            assertThat(jdbc.getDataSource()).isNotNull();
            var dadosLegados = stmt.executeQuery("select cpf_criptografado,cpf_indice,nascimento_criptografado from public.usuario where id=100");
            assertThat(dadosLegados.next()).isTrue();
            assertThat(dadosLegados.getString(1)).isNull(); assertThat(dadosLegados.getString(2)).isNull(); assertThat(dadosLegados.getString(3)).isNull();
            assertThatThrownBy(() -> stmt.execute("select senha_hash from public.usuario")).isInstanceOf(SQLException.class);
        }
    }

    @Autowired com.agendaSa.usuarios.service.UsuarioService cadastro;
    @Autowired com.agendaSa.usuarios.service.DadosPessoaisService dados;
    @org.junit.jupiter.params.ParameterizedTest @org.junit.jupiter.params.provider.EnumSource(Perfil.class)
    void cadastroCompletoCriptografadoTodosPerfis(Perfil perfil) {
        String cpf = switch(perfil) { case ADMIN -> "52998224725"; case MEDICO -> "11144477735"; case PACIENTE -> "12345678909"; };
        var request = new com.agendaSa.usuarios.dto.DadosPessoaisRequest(cpf,java.time.LocalDate.of(1990,5,20),"+5548999999999","Rua ficticia");
        var criado = cadastro.criar(new com.agendaSa.usuarios.dto.CriarUsuarioRequest("Pessoa",perfil.name()+"@example.com",perfil,request));
        assertThat(criado.cadastroCompleto()).isTrue();
        var row = jdbc.queryForMap("select cpf_criptografado,nascimento_criptografado,telefone_criptografado,endereco_criptografado,cpf_indice from usuario where id=?",criado.id());
        assertThat(row.values()).allSatisfy(value -> assertThat(value.toString()).doesNotContain(cpf,"1990-05-20","+5548999999999","Rua ficticia"));
        assertThat(dados.consultar(criado.id()).cpf()).isEqualTo(cpf);
        assertThatThrownBy(() -> cadastro.criar(new com.agendaSa.usuarios.dto.CriarUsuarioRequest("Outra","duplicate-"+perfil.name()+"@example.com",Perfil.PACIENTE,request)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        cadastro.atualizar(criado.id(),new com.agendaSa.usuarios.dto.AtualizarUsuarioRequest("Alterada",criado.email(),perfil,true,
                new com.agendaSa.usuarios.dto.DadosPessoaisRequest(cpf,java.time.LocalDate.of(1980,2,29),null,null)));
        assertThat(dados.consultar(criado.id()).dataNascimento()).isEqualTo(java.time.LocalDate.of(1980,2,29));
        assertThat(dados.consultar(criado.id()).telefone()).isNull();
        cadastro.desativar(criado.id());
        assertThatThrownBy(() -> cadastro.criar(new com.agendaSa.usuarios.dto.CriarUsuarioRequest("Outra","inactive-"+perfil.name()+"@example.com",Perfil.MEDICO,request)))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void masterLegadoPermaneceIncompletoERegularizavel() {
        var master = usuarios.findByEmailIgnoreCase("master@gmail.com").orElseThrow();
        assertThat(master.isCadastroCompleto()).isFalse();
        assertThat(master.isAtivo()).isTrue();
    }

    @Test void cpfConcorrenteTemSomenteUmCadastro() throws Exception {
        var barrier = new CyclicBarrier(2);
        var pessoais = new com.agendaSa.usuarios.dto.DadosPessoaisRequest("98765432100",java.time.LocalDate.of(1990,1,1),null,null);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var calls = new java.util.ArrayList<Future<Boolean>>();
            for(int i=0;i<2;i++) {
                final int index=i;
                calls.add(executor.submit(() -> {
                    barrier.await(10,TimeUnit.SECONDS);
                    try { cadastro.criar(new com.agendaSa.usuarios.dto.CriarUsuarioRequest("Concorrente","cpf-race-"+index+"@example.com",Perfil.PACIENTE,pessoais)); return true; }
                    catch(org.springframework.web.server.ResponseStatusException ex) {
                        assertThat(ex.getStatusCode().value()).isEqualTo(409); return false;
                    }
                }));
            }
            assertThat(List.of(calls.get(0).get(20,TimeUnit.SECONDS),calls.get(1).get(20,TimeUnit.SECONDS))).containsExactlyInAnyOrder(true,false);
        }
        assertThat(jdbc.queryForObject("select count(*) from usuario where email like 'cpf-race-%'",Long.class)).isEqualTo(1);
    }
}
