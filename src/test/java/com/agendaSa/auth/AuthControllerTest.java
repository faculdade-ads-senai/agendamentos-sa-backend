package com.agendaSa.auth;
import com.agendaSa.auth.controller.AuthController;
import com.agendaSa.shared.enums.Perfil;
import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
class AuthControllerTest {
    @Test void meRetornaContratoLocalSemCredenciaisGoogle() {
        var repository = mock(UsuarioRepository.class);
        var user = new Usuario();
        user.setId(1); user.setNome("Ana"); user.setEmail("ana@example.com");
        user.setPerfil(Perfil.PACIENTE); user.setAtivo(true);
        when(repository.findByGoogleSub("sub")).thenReturn(Optional.of(user));
        var google = IdentidadeGoogleServiceTest.google("sub", "ana@example.com", true);
        var auth = new OAuth2AuthenticationToken(google, google.getAuthorities(), "google");
        var result = new AuthController(repository).me(auth);
        assertThat(result.getBody().perfil()).isEqualTo(Perfil.PACIENTE);
        assertThat(result.getBody().nome()).isEqualTo("Ana");
        assertThat(result.getHeaders().getCacheControl()).isEqualTo("no-store");
    }
}
