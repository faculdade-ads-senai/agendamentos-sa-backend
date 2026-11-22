package com.agendaSa.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Component
public class MasterProvisioner implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final String email;
    public MasterProvisioner(JdbcTemplate jdbc, @Value("${app.master.email}") String email) {
        this.jdbc = jdbc;
        this.email = email.strip().toLowerCase(Locale.ROOT);
        if (!this.email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || this.email.length() > 254) throw new IllegalArgumentException("MASTER_EMAIL inválido");
    }
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Serializa inicializações concorrentes de múltiplas instâncias no PostgreSQL.
        jdbc.execute("SELECT pg_advisory_xact_lock(219864531)");
        var masters = jdbc.queryForList("SELECT email FROM usuario WHERE master", String.class);
        if (!masters.isEmpty()) {
            if (!masters.getFirst().equalsIgnoreCase(email)) throw new IllegalStateException("MASTER_EMAIL diverge do Master provisionado; alteração requer migração controlada.");
            return;
        }
        var existentes = jdbc.queryForList("SELECT id FROM usuario WHERE lower(email) = ?", Long.class, email);
        if (!existentes.isEmpty()) {
            int count = jdbc.update("UPDATE usuario SET master = true WHERE id = ? AND perfil = 'ADMIN' AND ativo AND google_id IS NULL", existentes.getFirst());
            if (count != 1) throw new IllegalStateException("Cadastro existente incompatível com o provisionamento Master.");
        } else {
            jdbc.update("INSERT INTO usuario(nome, email, perfil, ativo, master) VALUES (?, ?, 'ADMIN', true, true)", "Master", email);
        }
    }
}