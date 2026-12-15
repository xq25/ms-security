package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ADR-025: solo se cierran las sesiones de recuperar contraseña activas; las de login no se tocan. */
@ExtendWith(MockitoExtension.class)
class PasswordResetSessionsTest {

    @Mock private SessionRepository sessionRepository;
    @InjectMocks private PasswordResetSessions passwordResetSessions;

    private static Session session(String id, boolean reset, boolean active) {
        Session session = new Session(id);
        if (reset) session.setScope(Session.PASSWORD_RESET_SCOPE);
        session.setActive(active);
        return session;
    }

    @Test
    @DisplayName("cierra las de recuperar contraseña activas y deja las de login y las ya cerradas")
    void cierraSoloLasDeReset() {
        Session reset1 = session("r-1", true, true);
        Session reset2 = session("r-2", true, true);
        Session login = session("l-1", false, true);
        Session cerrada = session("r-3", true, false);
        when(sessionRepository.findByUserId("u-1")).thenReturn(List.of(reset1, login, reset2, cerrada));

        passwordResetSessions.closeAllOf("u-1");

        assertFalse(reset1.isActive());
        assertFalse(reset2.isActive());
        assertTrue(login.isActive());
        verify(sessionRepository).save(reset1);
        verify(sessionRepository).save(reset2);
        verify(sessionRepository, never()).save(login);
        verify(sessionRepository, never()).save(cerrada);
    }

    @Test
    @DisplayName("sin sesiones no guarda nada")
    void sinSesiones() {
        when(sessionRepository.findByUserId("u-1")).thenReturn(List.of());

        passwordResetSessions.closeAllOf("u-1");

        verify(sessionRepository, never()).save(any());
    }
}
