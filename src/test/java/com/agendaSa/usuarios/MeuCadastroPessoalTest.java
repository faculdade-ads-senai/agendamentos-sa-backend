package com.agendaSa.usuarios;

import com.agendaSa.usuarios.model.Usuario;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import com.agendaSa.usuarios.service.*;
import com.agendaSa.usuarios.dto.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class MeuCadastroPessoalTest {
    @Test void atualizaContatoSemAlterarIdentidadeEPreservaOmitidos() {
        var repository = mock(UsuarioRepository.class);
        var usuario = new Usuario(); usuario.setId(8); usuario.setGoogleSub("sub");
        usuario.setAtivo(true); usuario.setAtivadoEm(OffsetDateTime.now());
        when(repository.findByGoogleSub("sub")).thenReturn(Optional.of(usuario));
        when(repository.lockById(8)).thenReturn(Optional.of(usuario));
        when(repository.saveAndFlush(usuario)).thenReturn(usuario);
        var dados = new DadosPessoaisService(repository,DadosPessoaisTest.crypto());
        dados.aplicar(usuario,new DadosPessoaisRequest("52998224725",LocalDate.of(1990,1,1),"+5548999999999","Endereco ficticio"));
        String cpf = usuario.getCpfCriptografado(), birth = usuario.getNascimentoCriptografado(), phone = usuario.getTelefoneCriptografado();
        var meu = new MeuUsuarioService(repository,dados);
        meu.atualizar("sub",new AtualizarMeuUsuarioRequest("Nome novo"));
        assertThat(usuario.getTelefoneCriptografado()).isEqualTo(phone);
        var update = new AtualizarMeuUsuarioRequest("Nome novo"); update.setTelefone(null); update.setEndereco("Outro endereco");
        meu.atualizar("sub",update);
        assertThat(usuario.getCpfCriptografado()).isEqualTo(cpf);
        assertThat(usuario.getNascimentoCriptografado()).isEqualTo(birth);
        assertThat(meu.dadosPessoais("sub").telefone()).isNull();
        assertThat(meu.dadosPessoais("sub").endereco()).isEqualTo("Outro endereco");
        assertThatThrownBy(() -> meu.dadosPessoais("outro-sub")).isInstanceOf(org.springframework.security.oauth2.core.OAuth2AuthenticationException.class);
    }
}
