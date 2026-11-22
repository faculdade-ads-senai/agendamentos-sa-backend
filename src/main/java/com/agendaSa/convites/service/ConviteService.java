package com.agendaSa.convites.service;

import com.agendaSa.convites.dto.ConviteResponse;
import com.agendaSa.convites.model.ConviteUsuario;
import com.agendaSa.convites.repository.ConviteRepository;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

@Service
public class ConviteService {
    private final ConviteRepository convites;
    private final UsuarioRepository usuarios;
    private final String baseUrl;
    private final Duration validade;
    private final SecureRandom random = new SecureRandom();

    public ConviteService(ConviteRepository convites, UsuarioRepository usuarios,
            @Value("${app.convites.base-url}") String baseUrl,
            @Value("${app.convites.validade:PT24H}") Duration validade) {
        this.convites = convites;
        this.usuarios = usuarios;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.validade = validade;
        if (validade.isNegative() || validade.isZero()) throw new IllegalArgumentException("Validade de convite inválida");
    }

    @Transactional
    public ConviteResponse emitir(long usuarioId, long administradorId) {
        Usuario usuario = usuarios.lockById(usuarioId).orElseThrow(ConviteService::invalido);
        if (!usuario.isAtivo() || usuario.isMaster() || usuario.getAtivadoEm() != null || usuario.getGoogleSub() != null) throw invalido();
        convites.findByUsuarioIdOrderByIdDesc(usuarioId).stream()
                .filter(c -> c.getUtilizadoEm() == null && !c.isRevogado()).forEach(ConviteUsuario::revogar);
        convites.flush();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OffsetDateTime agora = OffsetDateTime.now();
        var convite = convites.saveAndFlush(new ConviteUsuario(usuarioId, administradorId, hash(token), agora, agora.plus(validade)));
        return ConviteResponse.from(convite, baseUrl + "/convite/" + token);
    }

    @Transactional(readOnly = true)
    public List<ConviteResponse> listar(long usuarioId) {
        return convites.findByUsuarioIdOrderByIdDesc(usuarioId).stream().map(c -> ConviteResponse.from(c, null)).toList();
    }

    @Transactional
    public void revogar(long usuarioId, long conviteId) {
        usuarios.lockById(usuarioId).orElseThrow(ConviteService::invalido);
        var c = convites.findById(conviteId).filter(x -> x.getUsuarioId() == usuarioId).orElseThrow(ConviteService::invalido);
        if (c.getUtilizadoEm() != null) throw invalido();
        c.revogar();
    }

    @Transactional(readOnly = true)
    public String validarToken(String token) {
        String hash = hash(token);
        convites.findByTokenHash(hash).filter(c -> c.valido(OffsetDateTime.now())).orElseThrow(ConviteService::invalido);
        return hash;
    }

    public static String hash(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalido();
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public static ResponseStatusException invalido() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Convite indisponível para esta operação.");
    }
}