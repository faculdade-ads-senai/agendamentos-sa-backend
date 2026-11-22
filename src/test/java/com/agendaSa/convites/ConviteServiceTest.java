package com.agendaSa.convites;

import com.agendaSa.convites.model.ConviteUsuario;
import com.agendaSa.convites.repository.ConviteRepository;
import com.agendaSa.convites.service.ConviteService;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConviteServiceTest {
    @Test void reemissaoRevogaAnteriorEGuardaSomenteHash() {
        var repository = mock(ConviteRepository.class);
        var usuarios = mock(UsuarioRepository.class);
        var usuario = new Usuario(); usuario.setId(2); usuario.setAtivo(true);
        var anterior = new ConviteUsuario(2, 1, "anterior", OffsetDateTime.now(), OffsetDateTime.now().plusHours(1));
        when(usuarios.lockById(2)).thenReturn(Optional.of(usuario));
        when(repository.findByUsuarioIdOrderByIdDesc(2)).thenReturn(List.of(anterior));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        var service = new ConviteService(repository, usuarios, "https://api.example.com/", Duration.ofHours(24));
        var response = service.emitir(2, 1);
        assertThat(anterior.isRevogado()).isTrue();
        String token = response.link().substring(response.link().lastIndexOf('/') + 1);
        assertThat(token).hasSize(43);
        assertThat(ConviteService.hash(token)).hasSize(64).isNotEqualTo(token);
        verify(repository).saveAndFlush(any(ConviteUsuario.class));
        assertThat(response.expiraEm()).isAfter(response.criadoEm());
    }
    @Test void tokenMalformadoRejeitado() { assertThatThrownBy(() -> ConviteService.hash("qualquer")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class); }
}