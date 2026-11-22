package com.agendaSa.medicos.service;

import com.agendaSa.medicos.dto.*;
import com.agendaSa.medicos.model.Medico;
import com.agendaSa.medicos.repository.MedicoRepository;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import com.agendaSa.shared.enums.Perfil;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MedicoServiceTest {
    @Test void textosVaziosEUfInvalidaSaoRejeitadosPelaValidacao() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertFalse(validator.validate(new MedicoRequest(" ", "invalido", " ", "12", " ")).isEmpty());
            assertFalse(validator.validate(new AtualizarMedicoRequest(null, null, null, null, " ", null)).isEmpty());
        }
    }

    @Test void pacienteNaoPodePedirInativos() {
        var erro = assertThrows(ResponseStatusException.class, () -> service.listar(false, null,
                org.springframework.data.domain.PageRequest.of(0, 20), false));
        assertEquals(403, erro.getStatusCode().value());
    }
    private final MedicoRepository medicos = mock(MedicoRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final MedicoService service = new MedicoService(medicos, usuarios, entityManager);

    @Test void cadastroCriaContaEVinculo() {
        when(usuarios.saveAndFlush(any())).thenAnswer(c -> c.getArgument(0));
        when(medicos.saveAndFlush(any())).thenAnswer(c -> c.getArgument(0));
        var resposta = service.cadastrar(new MedicoRequest(" Ana ", " ANA@EMAIL.COM ", " 123 ", " sp ", " Clínica "));
        assertEquals("Ana", resposta.nome());
        assertEquals("ana@email.com", resposta.email());
        assertEquals("SP", resposta.ufCrm());
        verify(usuarios).saveAndFlush(argThat(u -> u.getPerfil() == Perfil.MEDICO && u.getSenha() == null));
        verify(medicos).saveAndFlush(argThat(m -> m.getUsuario() != null));
    }

    @Test void duplicidadeEmailRetornaConflito() {
        when(usuarios.existsByEmailIgnoreCase("ana@email.com")).thenReturn(true);
        var erro = assertThrows(ResponseStatusException.class, () -> service.cadastrar(
                new MedicoRequest("Ana", "ana@email.com", "123", "SP", "Clínica")));
        assertEquals(409, erro.getStatusCode().value());
        verify(medicos, never()).saveAndFlush(any());
    }

    @Test void patchDesativaEPreservaCamposAusentes() {
        Medico medico = new Medico();
        medico.setNome("Ana"); medico.setCrm("123"); medico.setUfCrm("SP");
        when(medicos.buscarPorIdComBloqueio(1L)).thenReturn(Optional.of(medico));
        var resposta = service.atualizar(1L, new AtualizarMedicoRequest(null, null, null, null, null, false));
        assertFalse(resposta.ativo());
        assertEquals("123", resposta.crm());
        verify(medicos).flush();
    }

    @Test void patchVazioRetorna400() {
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L,
                new AtualizarMedicoRequest(null, null, null, null, null, null)));
        assertEquals(400, erro.getStatusCode().value());
    }

    @Test void buscaLegadoSemUsuario() {
        Medico medico = new Medico(); medico.setNome("Legado");
        when(medicos.findById(1L)).thenReturn(Optional.of(medico));
        assertEquals("Legado", service.buscar(1L).nome());
        assertNull(service.buscar(1L).email());
    }
}
