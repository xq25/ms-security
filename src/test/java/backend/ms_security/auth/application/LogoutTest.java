package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** ADR-015, S-16: el logout cierra solo la sesión del token que llega. */
@ExtendWith(MockitoExtension.class)
class LogoutTest {

    @Mock private TokenVerifier tokenVerifier;
    @Mock private SessionRepository sessionRepository;
    @InjectMocks private Logout logout;

    private Session session(String token, boolean active) {
        Session session = new Session("s-1", token, null, null, null);
        session.setActive(active);
        return session;
    }

    @Test
    @DisplayName("cierra la sesión del token: la marca inactiva y la guarda")
    void cierraLaPropia() {
        Session session = session("jwt-ana", true);
        when(tokenVerifier.sessionIdFrom("jwt-ana")).thenReturn(Optional.of("s-1"));
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session));

        assertTrue(logout.logout("jwt-ana"));
        assertFalse(session.isActive());
        verify(sessionRepository).save(session);
    }

    @Test
    @DisplayName("sin token, o con un token inválido o vencido: false y no toca nada")
    void sinToken() {
        when(tokenVerifier.sessionIdFrom("basura")).thenReturn(Optional.empty());

        assertFalse(logout.logout(null));
        assertFalse(logout.logout("  "));
        assertFalse(logout.logout("basura"));
        verifyNoInteractions(sessionRepository);
    }

    @Test
    @DisplayName("sesión ya cerrada, inexistente o con otro token guardado: false y no guarda")
    void noEsLaSesionDelToken() {
        when(tokenVerifier.sessionIdFrom(any())).thenReturn(Optional.of("s-1"));
        when(sessionRepository.findById("s-1"))
                .thenReturn(Optional.of(session("jwt-ana", false)))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(session("otro-jwt", true)));

        assertFalse(logout.logout("jwt-ana"));
        assertFalse(logout.logout("jwt-ana"));
        assertFalse(logout.logout("jwt-ana"));
        verify(sessionRepository, never()).save(any());
    }
}
