package backend.ms_security.auth.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Antes: SecurityServiceTest.Logout. La invalidación en sí se prueba en SessionServiceTest. */
@ExtendWith(MockitoExtension.class)
class LogoutTest {

    @Mock private SessionService sessionService;
    @InjectMocks private Logout logout;

    @Test
    @DisplayName("marca la sesión como inactiva a partir de su id")
    void invalidaLaSesion() {
        when(sessionService.invalidateSession("s-1")).thenReturn(true);

        assertTrue(logout.logout("s-1"));
    }

    @Test
    @DisplayName("devuelve false si la sesión no existe")
    void sesionInexistente() {
        when(sessionService.invalidateSession("s-x")).thenReturn(false);

        assertFalse(logout.logout("s-x"));
    }

    @Test
    @DisplayName("B-7 corregido: sin id (o vacío) responde 400 y no consulta; antes findById(null) respondía 500")
    void sinId() {
        assertInvalidRequest("El id de la sesión es obligatorio", () -> logout.logout(null));
        assertInvalidRequest("El id de la sesión es obligatorio", () -> logout.logout("  "));
        verifyNoInteractions(sessionService);
    }
}
