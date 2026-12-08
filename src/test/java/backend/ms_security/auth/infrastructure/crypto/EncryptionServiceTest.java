package backend.ms_security.auth.infrastructure.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Caracterización de EncryptionService (ADR-005; se reemplaza según ADR-012).
 */
class EncryptionServiceTest {

    private final EncryptionService encryptionService = new EncryptionService();

    @Test
    @DisplayName("devuelve el SHA-256 en hexadecimal (vector conocido de \"abc\")")
    void sha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                encryptionService.convertSHA256("abc"));
    }

    @Test
    @DisplayName("BUG CONOCIDO S-6: sin sal: la misma contraseña da siempre el mismo hash")
    void sinSal() {
        assertEquals(encryptionService.convertSHA256("123456"), encryptionService.convertSHA256("123456"));
        assertEquals("8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92",
                encryptionService.convertSHA256("123456"));
    }

    @Test
    @DisplayName("BUG CONOCIDO P-4: con null lanza NullPointerException")
    void nullLanzaExcepcion() {
        assertThrows(NullPointerException.class, () -> encryptionService.convertSHA256(null));
    }
}
