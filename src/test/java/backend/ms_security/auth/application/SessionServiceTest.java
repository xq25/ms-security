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
    @DisplayName("BUG CONOCIDO S-9: find y findById devuelven las sesiones con token y código 2FA")
    void consultasConSecretos() {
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
        assertNotFound("Sesión no encontrada", () -> sessionService.update("x", new Session()));
        assertNotFound("Sesión no encontrada", () -> sessionService.delete("x"));
        assertFalse(sessionService.invalidateSession("x"));
    }

    @Test
    @DisplayName("create guarda la sesión tal cual")
    void create() {
        Session nueva = session();
        when(sessionRepository.save(nueva)).thenReturn(nueva);

        Session response = sessionService.create(nueva);

        assertSame(nueva, response);
    }

    @Test
    @DisplayName("update reemplaza token, vencimiento, código, usuario y estado")
    void update() {
        Session actual = session();
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(actual));
        Session body = new Session(null, "otro-jwt", null, "999999", null);
        body.setActive(false);

        sessionService.update("s-1", body);

        assertEquals("otro-jwt", actual.getToken());
        assertNull(actual.getExpiration());
        assertEquals("999999", actual.getCode2FA());
        assertNull(actual.getUser());
        assertFalse(actual.isActive());
        verify(sessionRepository).save(actual);
    }

    @Test
    @DisplayName("delete borra la sesión")
    void delete() {
        Session actual = session();
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(actual));

        assertDoesNotThrow(() -> sessionService.delete("s-1"));
        verify(sessionRepository).delete(actual);
    }

    @Test
    @DisplayName("invalidateSession marca la sesión inactiva y la guarda")
    void invalidate() {
        Session actual = session();
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(actual));

        assertTrue(sessionService.invalidateSession("s-1"));
        assertFalse(actual.isActive());
        verify(sessionRepository).save(actual);
    }

    @Test
    @DisplayName("isTokenAlreadyUsed solo encuentra el token en sesiones inactivas")
    void tokenUsado() {
        when(sessionRepository.findInvalidatedByToken("usado")).thenReturn(Optional.ofNullable(session()));
        when(sessionRepository.findInvalidatedByToken("nuevo")).thenReturn(Optional.ofNullable(null));

        assertTrue(sessionService.isTokenAlreadyUsed("usado"));
        assertFalse(sessionService.isTokenAlreadyUsed("nuevo"));
        verify(sessionRepository, never()).save(any());
    }
}
