package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.UnauthorizedException;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Verificación del código 2FA (ADR-014, S-4): vencimiento, intentos y un solo uso. */
@ExtendWith(MockitoExtension.class)
class VerifySecondFactorTest {

    private static final Date TOKEN_EXPIRY = new Date(System.currentTimeMillis() + 3_600_000);

    @Mock private SessionRepository sessionRepository;

    private VerifySecondFactor verifySecondFactor;

    @BeforeEach
    void setUp() {
        verifySecondFactor = new VerifySecondFactor(sessionRepository);
    }

    private Session pendingSession(Date codeExpiration) {
        Session session = new Session("s-1", "jwt", TOKEN_EXPIRY, "123456", new User("u-1", "Ana", "ana@test.local", null));
        session.setActive(false);
        session.setCode2FAExpiration(codeExpiration);
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session));
        return session;
    }

    private Session pendingSession() {
        return pendingSession(new Date(System.currentTimeMillis() + 300_000));
    }

    private void stubSaveReturnsArgument() {
        when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private void assertUnauthorized(String message, Runnable action) {
        UnauthorizedException ex = assertThrows(UnauthorizedException.class, action::run);
        assertEquals(message, ex.getMessage());
    }

    @Test
    @DisplayName("con el código correcto activa la sesión, borra el código y la devuelve")
    void codigoCorrecto() {
        Session session = pendingSession();
        stubSaveReturnsArgument();

        Session result = verifySecondFactor.verify("123456", "s-1").orElseThrow();

        assertSame(session, result);
        assertTrue(result.isActive());
        assertNull(result.getCode2FA());
        assertNull(result.getCode2FAExpiration());
        assertEquals(0, result.getFailedAttempts());
        verify(sessionRepository).save(session);
    }

    @Test
    @DisplayName("S-4: el código sirve una sola vez: repetirlo responde \"inválido\"")
    void unSoloUso() {
        Session session = pendingSession();
        stubSaveReturnsArgument();
        verifySecondFactor.verify("123456", "s-1");

        assertTrue(verifySecondFactor.verify("123456", "s-1").isEmpty());
        verify(sessionRepository, times(1)).save(session);
    }

    @Test
    @DisplayName("con código incorrecto no responde sesión y cuenta el intento")
    void codigoIncorrecto() {
        Session session = pendingSession();

        assertTrue(verifySecondFactor.verify("000000", "s-1").isEmpty());

        assertFalse(session.isActive());
        assertEquals(1, session.getFailedAttempts());
        verify(sessionRepository).save(session);
    }

    @Test
    @DisplayName("S-4 corregido: al quinto intento fallido borra la sesión: \"Demasiados intentos\", y el código correcto ya no sirve")
    void limiteDeIntentos() {
        Session session = pendingSession();

        for (int i = 1; i < VerifySecondFactor.MAX_FAILED_ATTEMPTS; i++) {
            assertTrue(verifySecondFactor.verify("000000", "s-1").isEmpty());
        }
        assertEquals(4, session.getFailedAttempts());
        assertUnauthorized(VerifySecondFactor.TOO_MANY_ATTEMPTS, () -> verifySecondFactor.verify("000000", "s-1"));
        verify(sessionRepository).delete(session);

        when(sessionRepository.findById("s-1")).thenReturn(Optional.empty());
        assertTrue(verifySecondFactor.verify("123456", "s-1").isEmpty());
    }

    @Test
    @DisplayName("S-4 corregido: con el código vencido borra la sesión: \"El código 2FA expiró\", aunque el código sea correcto")
    void codigoVencido() {
        Session session = pendingSession(new Date(System.currentTimeMillis() - 1_000));

        assertUnauthorized(VerifySecondFactor.EXPIRED, () -> verifySecondFactor.verify("123456", "s-1"));

        assertFalse(session.isActive());
        verify(sessionRepository).delete(session);
        verify(sessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("una sesión pendiente sin vencimiento (anterior a la fase 5) se trata como vencida")
    void sinVencimiento() {
        Session session = pendingSession(null);

        assertUnauthorized(VerifySecondFactor.EXPIRED, () -> verifySecondFactor.verify("123456", "s-1"));
        verify(sessionRepository).delete(session);
    }

    @Test
    @DisplayName("una sesión ya activa no se reactiva ni cuenta intentos")
    void sesionActiva() {
        Session active = new Session("s-1", "jwt", TOKEN_EXPIRY, "NOT-FOUND", null);
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(active));

        assertTrue(verifySecondFactor.verify("NOT-FOUND", "s-1").isEmpty());
        verify(sessionRepository, never()).save(any());
        verify(sessionRepository, never()).delete(any());
    }

    @Test
    @DisplayName("si la sesión no existe, o faltan el id o el código, no responde sesión")
    void sesionInexistente() {
        when(sessionRepository.findById("x")).thenReturn(Optional.empty());

        assertTrue(verifySecondFactor.verify("123456", "x").isEmpty());
        assertTrue(verifySecondFactor.verify("123456", null).isEmpty());

        Session session = pendingSession();
        assertTrue(verifySecondFactor.verify(null, "s-1").isEmpty());
        assertEquals(1, session.getFailedAttempts());
    }
}
