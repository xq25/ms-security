package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import org.junit.jupiter.api.BeforeEach;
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

/** ADR-025: qué sesiones se cierran al pedir o abrir un enlace y al cambiar la contraseña. */
@ExtendWith(MockitoExtension.class)
class UserSessionsTest {

    @Mock private SessionRepository sessionRepository;
    @InjectMocks private UserSessions userSessions;

    private Session reset1;
    private Session reset2;
    private Session login1;
    private Session login2;
    private Session cerrada;

    private static Session session(String id, boolean reset, boolean active) {
        Session session = new Session(id);
        if (reset) session.setScope(Session.PASSWORD_RESET_SCOPE);
        session.setActive(active);
        return session;
    }

    @BeforeEach
    void setUp() {
        reset1 = session("r-1", true, true);
        reset2 = session("r-2", true, true);
        login1 = session("l-1", false, true);
        login2 = session("l-2", false, true);
        cerrada = session("r-3", true, false);
    }

    @Test
    @DisplayName("closePasswordResetsOf: cierra las de recuperar contraseña activas y no toca las de login")
    void soloLasDeReset() {
        when(sessionRepository.findByUserId("u-1")).thenReturn(List.of(reset1, login1, reset2, cerrada));

        userSessions.closePasswordResetsOf("u-1");

        assertFalse(reset1.isActive());
        assertFalse(reset2.isActive());
        assertTrue(login1.isActive());
        verify(sessionRepository, never()).save(login1);
        verify(sessionRepository, never()).save(cerrada);
    }

    @Test
    @DisplayName("closeAllExcept: cierra login y recuperación, y conserva solo la sesión indicada")
    void todasMenosUna() {
        when(sessionRepository.findByUserId("u-1")).thenReturn(List.of(reset1, login1, login2, cerrada));

        userSessions.closeAllExcept("u-1", "l-1");

        assertTrue(login1.isActive());
        assertFalse(login2.isActive());
        assertFalse(reset1.isActive());
        verify(sessionRepository).save(login2);
        verify(sessionRepository).save(reset1);
        verify(sessionRepository, never()).save(login1);
        verify(sessionRepository, never()).save(cerrada);
    }

    @Test
    @DisplayName("closeAllExcept sin sesión a conservar: cierra todas las activas")
    void todas() {
        when(sessionRepository.findByUserId("u-1")).thenReturn(List.of(reset1, login1));

        userSessions.closeAllExcept("u-1", null);

        assertFalse(reset1.isActive());
        assertFalse(login1.isActive());
    }

    @Test
    @DisplayName("sin sesiones no guarda nada")
    void sinSesiones() {
        when(sessionRepository.findByUserId("u-1")).thenReturn(List.of());

        userSessions.closeAllExcept("u-1", null);

        verify(sessionRepository, never()).save(any());
    }
}
