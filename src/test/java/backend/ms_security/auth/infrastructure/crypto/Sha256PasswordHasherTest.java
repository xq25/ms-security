package backend.ms_security.auth.infrastructure.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Caracterización de Sha256PasswordHasher (ADR-005; se reemplaza según ADR-012).
 */
class Sha256PasswordHasherTest {

    private final Sha256PasswordHasher hasher = new Sha256PasswordHasher();

    @Test
    @DisplayName("devuelve el SHA-256 en hexadecimal (vector conocido de \"abc\")")
    void sha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                hasher.hash("abc"));
    }

    @Test
    @DisplayName("BUG CONOCIDO S-6: sin sal: la misma contraseña da siempre el mismo hash")
    void sinSal() {
        assertEquals(hasher.hash("123456"), hasher.hash("123456"));
        assertEquals("8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92",
                hasher.hash("123456"));
    }

    @Test
    @DisplayName("BUG CONOCIDO P-4: con null lanza NullPointerException")
    void nullLanzaExcepcion() {
        assertThrows(NullPointerException.class, () -> hasher.hash(null));
    }

    @Test
    @DisplayName("matches compara la contraseña en claro con el hash guardado")
    void matches() {
        String stored = hasher.hash("Clave123");

        assertTrue(hasher.matches("Clave123", stored));
        assertFalse(hasher.matches("otra", stored));
    }
}
