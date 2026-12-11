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
    @DisplayName("BUG CONOCIDO S-4: 6 caracteres, pero solo 10 000 valores: siempre empieza por \"00\"")
    void soloDiezMilValores() {
        for (int i = 0; i < 2_000; i++) {
            String code = generator.generate();
            assertEquals(6, code.length());
            assertTrue(code.startsWith("00"), code);
            assertTrue(Integer.parseInt(code) < 10_000, code);
        }
    }
}
