package backend.ms_security.auth.infrastructure.notification;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * S-8 (ADR-015): el correo del destinatario se registra enmascarado.
 */
class NotificationServiceTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @DisplayName("maskEmail deja la primera letra y el dominio")
    @CsvSource({
            "ana@test.local, a***@test.local",
            "a@gmail.com, a***@gmail.com",
            "sin-arroba, ***",
            "@dominio.com, ***"
    })
    void enmascara(String email, String expected) {
        assertEquals(expected, NotificationService.maskEmail(email));
    }
}
