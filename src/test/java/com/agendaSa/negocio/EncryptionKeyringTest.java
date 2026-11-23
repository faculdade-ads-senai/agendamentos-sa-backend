package com.agendaSa.negocio;

import static org.assertj.core.api.Assertions.*;

import com.agendaSa.shared.crypto.*;

import org.junit.jupiter.api.Test;

import java.util.Base64;

class EncryptionKeyringTest {
    String key(int value) {
        byte[] k = new byte[32];
        java.util.Arrays.fill(k, (byte) value);
        return Base64.getEncoder().encodeToString(k);
    }

    @Test
    void roundtripNonceEAad() {
        var crypto = new EncryptionKeyring(key(4), "v1", "{}");
        var first = crypto.encrypt("calendar:1", "fake-refresh");
        var second = crypto.encrypt("calendar:1", "fake-refresh");
        assertThat(first).isNotEqualTo(second).doesNotContain("fake-refresh");
        assertThat(crypto.decrypt("calendar:1", first)).isEqualTo("fake-refresh");
        assertThatThrownBy(() -> crypto.decrypt("calendar:2", first))
                .isInstanceOf(DadosProtegidosException.class);
    }

    @Test
    void adulteracaoEChaveIncorreta() {
        var crypto = new EncryptionKeyring(key(4), "v1", "{}");
        var value = crypto.encrypt("context", "fake-refresh");
        var parts = value.split(":");
        var bytes = Base64.getUrlDecoder().decode(parts[3]);
        bytes[0] ^= 1;
        var modified =
                String.join(
                        ":",
                        parts[0],
                        parts[1],
                        parts[2],
                        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
        assertThatThrownBy(() -> crypto.decrypt("context", modified))
                .isInstanceOf(DadosProtegidosException.class);
        assertThatThrownBy(
                        () -> new EncryptionKeyring(key(5), "v1", "{}").decrypt("context", value))
                .isInstanceOf(DadosProtegidosException.class);
    }

    @Test
    void rotacaoPreservaVersaoAnterior() {
        var old = new EncryptionKeyring(key(4), "old", "{}");
        var value = old.encrypt("context", "fake-refresh");
        var rotated = new EncryptionKeyring(key(5), "new", "{\"old\":\"" + key(4) + "\"}");
        assertThat(rotated.decrypt("context", value)).isEqualTo("fake-refresh");
        assertThat(rotated.encrypt("context", "next")).startsWith("v1:new:");
    }

    @Test
    void chaveAusenteOuInvalidaFalha() {
        assertThatThrownBy(() -> new EncryptionKeyring("", "1", "{}"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new EncryptionKeyring(key(4), "", "{}"))
                .isInstanceOf(IllegalStateException.class);
    }
}
