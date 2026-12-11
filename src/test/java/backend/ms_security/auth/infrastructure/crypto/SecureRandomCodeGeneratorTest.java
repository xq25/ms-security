package backend.ms_security.auth.infrastructure.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Caracterización de SecureRandomCodeGenerator (ADR-005). Antes estaba en JwtServiceTest.
 */
class SecureRandomCodeGeneratorTest {

    private final SecureRandomCodeGenerator generator = new SecureRandomCodeGenerator();

    @Test
    @DisplayName("S-4 corregido: 6 dígitos con todo el rango 000000-999999, no solo los que empiezan por \"00\"")
    void seisDigitosReales() {
        boolean above10k = false;
        for (int i = 0; i < 2_000; i++) {
            String code = generator.generate();
            assertTrue(code.matches("\\d{6}"), code);
            above10k |= Integer.parseInt(code) >= 10_000;
        }
        // La probabilidad de que 2 000 códigos caigan todos bajo 10 000 es 0,01^2000: imposible en la práctica.
        assertTrue(above10k);
    }
}
