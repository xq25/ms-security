package backend.ms_security.auth.infrastructure.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PBKDF2 con migración desde SHA-256 (ADR-012, S-6). Usa pocas iteraciones para que las pruebas sean rápidas.
 */
class Pbkdf2PasswordHasherTest {

    /** SHA-256 sin sal de "123456", como los guarda la base actual. */
    private static final String LEGACY_123456 = "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92";

    private final Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher(1_000);

    @Nested
    @DisplayName("hash")
    class Hash {

        @Test
        @DisplayName("formato pbkdf2-sha256$iteraciones$sal$hash, con sal de 16 bytes y hash de 32")
        void formato() {
            String[] parts = hasher.hash("Clave123").split("\\$");

            assertEquals(4, parts.length);
            assertEquals("pbkdf2-sha256", parts[0]);
            assertEquals("1000", parts[1]);
            assertEquals(16, Base64.getDecoder().decode(parts[2]).length);
            assertEquals(32, Base64.getDecoder().decode(parts[3]).length);
        }

        @Test
        @DisplayName("S-6 corregido: con sal; la misma contraseña da hashes distintos, y ambos la verifican")
        void conSal() {
            String a = hasher.hash("123456");
            String b = hasher.hash("123456");

            assertNotEquals(a, b);
            assertNotEquals(LEGACY_123456, a);
            assertTrue(hasher.matches("123456", a));
            assertTrue(hasher.matches("123456", b));
        }

        @Test
        @DisplayName("por defecto, 600 000 iteraciones (OWASP)")
        void iteracionesPorDefecto() {
            assertEquals(600_000, Pbkdf2PasswordHasher.DEFAULT_ITERATIONS);
        }

        @Test
        @DisplayName("con null lanza NullPointerException")
        void nulo() {
            assertThrows(NullPointerException.class, () -> hasher.hash(null));
        }

        @Test
        @DisplayName("iteraciones menores que 1 en la configuración: no arranca")
        void iteracionesInvalidas() {
            assertThrows(IllegalStateException.class, () -> new Pbkdf2PasswordHasher(0));
        }
    }

    @Nested
    @DisplayName("matches")
    class Matches {

        @Test
        @DisplayName("acepta la correcta y rechaza otra")
        void correcta() {
            String stored = hasher.hash("Clave123");

            assertTrue(hasher.matches("Clave123", stored));
            assertFalse(hasher.matches("clave123", stored));
            assertFalse(hasher.matches("", stored));
        }

        @Test
        @DisplayName("usa las iteraciones guardadas, no las configuradas")
        void iteracionesGuardadas() {
            String stored = new Pbkdf2PasswordHasher(500).hash("Clave123");

            assertTrue(hasher.matches("Clave123", stored));
        }

        @Test
        @DisplayName("migración: verifica los hashes SHA-256 de la base actual")
        void sha256Viejo() {
            assertTrue(hasher.matches("123456", LEGACY_123456));
            assertFalse(hasher.matches("1234567", LEGACY_123456));
        }

        @Test
        @DisplayName("null, vacío o formato desconocido: false, sin excepción")
        void invalidos() {
            assertFalse(hasher.matches(null, hasher.hash("x")));
            assertFalse(hasher.matches("x", null));
            assertFalse(hasher.matches("x", ""));
            assertFalse(hasher.matches("x", "texto-plano"));
            assertFalse(hasher.matches("x", "pbkdf2-sha256$abc$AAAA$AAAA"));
            assertFalse(hasher.matches("x", "pbkdf2-sha256$1000$%%%$AAAA"));
            assertFalse(hasher.matches("x", "pbkdf2-sha256$0$AAAA$AAAA"));
            assertFalse(hasher.matches("x", "bcrypt$1000$AAAA$AAAA"));
            assertFalse(hasher.matches("123456", LEGACY_123456.toUpperCase()));
        }
    }

    @Nested
    @DisplayName("needsRehash")
    class NeedsRehash {

        @Test
        @DisplayName("SHA-256 viejo: sí")
        void sha256() {
            assertTrue(hasher.needsRehash(LEGACY_123456));
        }

        @Test
        @DisplayName("PBKDF2 con las iteraciones configuradas o más: no")
        void actual() {
            assertFalse(hasher.needsRehash(hasher.hash("x")));
            assertFalse(hasher.needsRehash(new Pbkdf2PasswordHasher(2_000).hash("x")));
        }

        @Test
        @DisplayName("PBKDF2 con menos iteraciones (se subieron en la configuración): sí")
        void menosIteraciones() {
            assertTrue(hasher.needsRehash(new Pbkdf2PasswordHasher(500).hash("x")));
        }

        @Test
        @DisplayName("null o formato desconocido: no (no hay nada que migrar)")
        void desconocido() {
            assertFalse(hasher.needsRehash(null));
            assertFalse(hasher.needsRehash("texto-plano"));
        }
    }
}
