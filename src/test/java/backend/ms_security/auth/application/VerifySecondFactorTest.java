package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Caracterización de la verificación del código 2FA (ADR-005). Antes: SecurityServiceTest.ValidateCode2FA. */
@ExtendWith(MockitoExtension.class)
class VerifySecondFactorTest {

    private static final Date EXPIRY = new Date(System.currentTimeMillis() + 3_600_000);

    @Mock private SessionRepository sessionRepository;
    @Mock private SessionService sessionService;

    private VerifySecondFactor verifySecondFactor;

    @BeforeEach
    void setUp() {
        verifySecondFactor = new VerifySecondFactor(sessionRepository, sessionService);
    }

    private Session pendingSession(Date expiration) {
        Session session = new Session("s-1", "jwt", expiration, "001234", new User("u-1", "Ana", "ana@test.local", null));
        session.setActive(false);
        return session;
    }

    private void stubUpdateReturnsArgument() {
        when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> inv.getArgument(1));
    }

    @Test
    @DisplayName("con el código correcto activa la sesión y la devuelve")
    void codigoCorrecto() {
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(pendingSession(EXPIRY)));
        stubUpdateReturnsArgument();

        Session result = verifySecondFactor.verify("001234", "s-1").orElseThrow();

        assertTrue(result.isActive());
        assertEquals("jwt", result.getToken());
    }

    @Test
    @DisplayName("con código incorrecto no responde sesión ni la actualiza")
    void codigoIncorrecto() {
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(pendingSession(EXPIRY)));

        assertTrue(verifySecondFactor.verify("999999", "s-1").isEmpty());
        verify(sessionService, never()).update(anyString(), any());
    }

    @Test
    @DisplayName("si la sesión no existe no responde sesión")
    void sesionInexistente() {
        when(sessionRepository.findById("s-x")).thenReturn(Optional.empty());

        assertTrue(verifySecondFactor.verify("001234", "s-x").isEmpty());
    }

    @Test
    @DisplayName("BUG CONOCIDO S-4: no comprueba vencimiento: acepta el código de una sesión vencida")
    void aceptaSesionVencida() {
        when(sessionRepository.findById("s-1"))
                .thenReturn(Optional.of(pendingSession(new Date(System.currentTimeMillis() - 3_600_000))));
        stubUpdateReturnsArgument();

        assertTrue(verifySecondFactor.verify("001234", "s-1").isPresent());
    }

    @Test
    @DisplayName("BUG CONOCIDO S-4: no limita intentos: después de varios fallos el código correcto sigue sirviendo")
    void sinLimiteDeIntentos() {
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(pendingSession(EXPIRY)));
        stubUpdateReturnsArgument();

        for (int i = 0; i < 20; i++) {
            assertTrue(verifySecondFactor.verify(String.format("%06d", 5000 + i), "s-1").isEmpty());
        }
        assertTrue(verifySecondFactor.verify("001234", "s-1").isPresent());
    }
}
