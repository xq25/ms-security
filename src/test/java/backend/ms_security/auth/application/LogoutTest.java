package backend.ms_security.auth.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
}
