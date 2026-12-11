package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de la sesión que crean registro, login, OAuth y la sesión temporal (ADR-005).
 * Antes estas comprobaciones estaban repartidas en SecurityServiceTest.
 */
@ExtendWith(MockitoExtension.class)
class SessionStarterTest {

    private static final String TOKEN = "jwt-de-prueba";
    private static final Date EXPIRY = new Date(System.currentTimeMillis() + 3_600_000);

    @Mock private TokenIssuer tokenIssuer;
    @Mock private TokenVerifier tokenVerifier;
    @Mock private SessionRepository sessionRepository;

    private SessionStarter starter;
    private User user;

    @BeforeEach
    void setUp() {
        starter = new SessionStarter(tokenIssuer, tokenVerifier, sessionRepository, 300_000L);
        user = new User("u-1", "Ana", "ana@test.local", "hash");
    }

    /** Guardar asigna el id "s-1"; releer devuelve otra instancia, como la base. */
    private Session stubSaveAndReload() {
        when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> {
            Session s = inv.getArgument(0);
            s.setId("s-1");
            return s;
        });
        Session reloaded = new Session("s-1", TOKEN, EXPIRY, "NOT-FOUND", user);
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(reloaded));
        return reloaded;
    }

    private Session savedSession() {
        ArgumentCaptor<Session> captor = ArgumentCaptor.forClass(Session.class);
        verify(sessionRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("BUG CONOCIDO S-3: startActive (registro y OAuth) guarda una sesión activa, sin 2FA, ligada al usuario")
    void activa() {
        when(tokenIssuer.issue(user)).thenReturn(TOKEN);
        when(tokenVerifier.expirationOf(TOKEN)).thenReturn(Optional.of(EXPIRY));
        Session reloaded = stubSaveAndReload();

        Session result = starter.startActive(user);

        assertSame(reloaded, result);
        Session saved = savedSession();
        assertTrue(saved.isActive());
        assertEquals(TOKEN, saved.getToken());
        assertEquals(EXPIRY, saved.getExpiration());
        assertEquals("NOT-FOUND", saved.getCode2FA());
        assertSame(user, saved.getUser());
    }

    @Test
    @DisplayName("startPendingSecondFactor (login) guarda una sesión inactiva con el código 2FA, que vence a los 5 minutos (S-4)")
    void pendiente2FA() {
        when(tokenIssuer.issue(user)).thenReturn(TOKEN);
        when(tokenVerifier.expirationOf(TOKEN)).thenReturn(Optional.of(EXPIRY));
        stubSaveAndReload();
        long before = System.currentTimeMillis();

        starter.startPendingSecondFactor(user, "001234");

        Session saved = savedSession();
        assertFalse(saved.isActive());
        assertEquals("001234", saved.getCode2FA());
        assertEquals(0, saved.getFailedAttempts());
        assertSame(user, saved.getUser());
        long delta = saved.getCode2FAExpiration().getTime() - before;
        assertTrue(delta >= 300_000 && delta <= 301_000, "delta=" + delta);
        assertEquals(5, starter.secondFactorMinutes());
    }

    @Test
    @DisplayName("discard borra la sesión")
    void descarta() {
        Session session = new Session("s-1", TOKEN, EXPIRY, "001234", user);

        starter.discard(session);

        verify(sessionRepository).delete(session);
    }

    @Test
    @DisplayName("BUG CONOCIDO S-5: startWithToken (enlace de reset) guarda una sesión activa con el token recibido")
    void conTokenExistente() {
        when(tokenVerifier.expirationOf("reset-token")).thenReturn(Optional.of(EXPIRY));
        stubSaveAndReload();

        starter.startWithToken(user, "reset-token");

        Session saved = savedSession();
        // Activa: no cuenta como "usada" para isTokenAlreadyUsed, que solo busca sesiones inactivas.
        assertTrue(saved.isActive());
        assertEquals("reset-token", saved.getToken());
        verifyNoInteractions(tokenIssuer);
    }
}
