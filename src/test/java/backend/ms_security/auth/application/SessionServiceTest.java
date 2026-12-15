package backend.ms_security.auth.application;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de SessionService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock private SessionRepository sessionRepository;
    @InjectMocks private SessionService sessionService;

    private Session session() {
        return new Session("s-1", "jwt", new Date(), "001234", new User("u-1", "Ana", "ana@test.local", "hash"));
    }

    @Test
    @DisplayName("find y findById devuelven la sesión del dominio; el controlador la responde sin secretos (S-9, SessionSummary)")
    void consultas() {
        when(sessionRepository.findAll()).thenReturn(List.of(session()));
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session()));

        Session listed = sessionService.find().get(0);
        assertEquals("jwt", listed.getToken());
        assertEquals("001234", listed.getCode2FA());
        assertDoesNotThrow(() -> sessionService.findById("s-1"));
    }

    @Test
    @DisplayName("no encontrada: mensajes de error")
    void noEncontrada() {
        when(sessionRepository.findById("x")).thenReturn(Optional.empty());

        assertNotFound("Sesión no encontrada", () -> sessionService.findById("x"));
        assertNotFound("Sesión no encontrada", () -> sessionService.delete("x"));
    }

    @Test
    @DisplayName("delete borra la sesión")
    void delete() {
        Session actual = session();
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(actual));

        assertDoesNotThrow(() -> sessionService.delete("s-1"));
        verify(sessionRepository).delete(actual);
    }

}
