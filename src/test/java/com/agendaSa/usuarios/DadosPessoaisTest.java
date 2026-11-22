package com.agendaSa.usuarios;

import com.agendaSa.shared.crypto.*;
import com.agendaSa.usuarios.dto.*;
import com.agendaSa.usuarios.validation.DadosPessoaisValidator;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class DadosPessoaisTest {
    static String key(int value) { byte[] bytes = new byte[32]; Arrays.fill(bytes, (byte)value); return Base64.getEncoder().encodeToString(bytes); }
    static DadosCryptoService crypto() { return new DadosCryptoService(key(1), "1", key(2), "{}"); }

    @Test void envelopesAleatoriosEAadAutenticados() {
        var crypto = crypto();
        String a = crypto.encrypt(7, "cpf", "52998224725");
        String b = crypto.encrypt(7, "cpf", "52998224725");
        assertThat(a).isNotEqualTo(b).doesNotContain("52998224725");
        assertThat(crypto.decrypt(7, "cpf", a)).isEqualTo("52998224725");
        assertThatThrownBy(() -> crypto.decrypt(8, "cpf", a)).isInstanceOf(DadosProtegidosException.class);
        assertThatThrownBy(() -> crypto.decrypt(7, "telefone", a)).isInstanceOf(DadosProtegidosException.class);
        assertThatThrownBy(() -> new DadosCryptoService(key(3), "1", key(2), "{}").decrypt(7,"cpf",a)).isInstanceOf(DadosProtegidosException.class);
        String[] parts = a.split(":"); byte[] payload = Base64.getUrlDecoder().decode(parts[3]); payload[0] ^= 1;
        parts[3] = Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
        assertThatThrownBy(() -> crypto.decrypt(7, "cpf", String.join(":", parts))).isInstanceOf(DadosProtegidosException.class);
    }
    @Test void versoesAnterioresEHmacEstavel() {
        var old = crypto(); String envelope = old.encrypt(1,"cpf","52998224725");
        var rotated = new DadosCryptoService(key(3),"2",key(2),"{\"1\":\""+key(1)+"\"}");
        assertThat(rotated.decrypt(1,"cpf",envelope)).isEqualTo("52998224725");
        assertThat(rotated.encrypt(1,"cpf","52998224725")).startsWith("v1:2:");
        assertThat(old.cpfIndex(DadosPessoaisValidator.normalizarCpf("529.982.247-25")))
                .isEqualTo(rotated.cpfIndex("52998224725")).hasSize(64);
    }
    @Test void configuracaoInvalidaFalhaSemSegredos() {
        for (String key : List.of("", "invalida", Base64.getEncoder().encodeToString(new byte[16])))
            assertThatThrownBy(() -> new DadosCryptoService(key,"1",key(2),"{}")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new DadosCryptoService(key(1),"1",key(1),"{}")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new DadosCryptoService(key(1),"",key(2),"{}")).isInstanceOf(IllegalStateException.class);
    }
    @Test void cpfDatasEContatos() {
        assertThat(DadosPessoaisValidator.validar(new DadosPessoaisRequest("529.982.247-25",LocalDate.of(2000,2,29),"+55 (48) 99999-9999"," Rua ")))
                .isEqualTo(new DadosPessoaisRequest("52998224725",LocalDate.of(2000,2,29),"+5548999999999","Rua"));
        for (String cpf : List.of("11111111111","52998224724","abc52998224725","123"))
            assertThatThrownBy(() -> DadosPessoaisValidator.normalizarCpf(cpf)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> DadosPessoaisValidator.validar(new DadosPessoaisRequest("52998224725",LocalDate.now().plusDays(2),null,null))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> DadosPessoaisValidator.validar(null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> DadosPessoaisValidator.telefone("48999999999")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(DadosPessoaisValidator.telefone(" ")).isNull();
    }
}
