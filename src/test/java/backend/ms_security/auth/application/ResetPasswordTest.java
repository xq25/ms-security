package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Caracterización de recuperar contraseña (ADR-005). Antes: SecurityServiceTest.ResetPassword y GetTemporalSession.
 */
@ExtendWith(MockitoExtension.class)
class ResetPasswordTest {

    private static final String EMAIL = "ana@test.local";

    @Mock private UserRepository userRepository;
    @Mock private TokenIssuer tokenIssuer;
    @Mock private TokenVerifier tokenVerifier;
    @Mock private SessionService sessionService;
    @Mock private SessionStarter sessionStarter;
    @Mock private NotificationSender notificationSender;

    private ResetPassword resetPassword;
    private User storedUser;

    @BeforeEach
    void setUp() {
        resetPassword = new ResetPassword(userRepository, tokenIssuer, tokenVerifier, sessionService, sessionStarter,
                notificationSender, 300_000L);
        storedUser = new User("u-1", "Ana", EMAIL, "hash");
    }

    @Nested
    @DisplayName("request (enviar el enlace)")
    class Request {

        @Test
        @DisplayName("si el correo existe envía un enlace con un token temporal de rest.expiration ms")
        void correoExistente() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issueTemporal(storedUser, 300_000L)).thenReturn("reset-token");

            resetPassword.request(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("?token=reset-token"));
        }

        @Test
        @DisplayName("BUG CONOCIDO B-2: el enlace apunta siempre a http://localhost:4200")
        void enlaceFijoALocalhost() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issueTemporal(storedUser, 300_000L)).thenReturn("reset-token");

            resetPassword.request(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("http://localhost:4200/reset-password?token=reset-token"));
        }

        @Test
        @DisplayName("ADR-007: si el envío falla no lanza error (la respuesta no revela si el correo existe)")
        void envioFallido() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issueTemporal(storedUser, 300_000L)).thenReturn("reset-token");
            doThrow(new ExternalServiceException("caído")).when(notificationSender).send(eq(EMAIL), anyString());

            assertDoesNotThrow(() -> resetPassword.request(EMAIL));
        }

        @Test
        @DisplayName("si el correo no existe no envía nada")
        void correoInexistente() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

            resetPassword.request(EMAIL);

            verifyNoInteractions(tokenIssuer, notificationSender);
        }
    }

    @Nested
    @DisplayName("openTemporalSession (abrir sesión con el token del enlace)")
    class OpenTemporalSession {

        @Test
        @DisplayName("BUG CONOCIDO S-5: convierte el token del correo en una sesión completa del usuario")
        void sesionCompleta() {
            when(tokenVerifier.userFrom("reset-token")).thenReturn(Optional.of(new User("u-1", "Ana", EMAIL, null)));
            when(sessionService.isTokenAlreadyUsed("reset-token")).thenReturn(false);
            when(userRepository.findById("u-1")).thenReturn(Optional.of(storedUser));
            Session session = new Session("s-1", "reset-token", null, "NOT-FOUND", storedUser);
            when(sessionStarter.startWithToken(storedUser, "reset-token")).thenReturn(session);

            assertSame(session, resetPassword.openTemporalSession("reset-token").orElseThrow());
        }

        @Test
        @DisplayName("si el usuario del token ya no existe, la sesión queda sin usuario (como antes)")
        void usuarioBorrado() {
            when(tokenVerifier.userFrom("reset-token")).thenReturn(Optional.of(new User("u-1", "Ana", EMAIL, null)));
            when(sessionService.isTokenAlreadyUsed("reset-token")).thenReturn(false);
            when(userRepository.findById("u-1")).thenReturn(Optional.empty());
            when(sessionStarter.startWithToken(null, "reset-token")).thenReturn(new Session("s-1"));

            assertTrue(resetPassword.openTemporalSession("reset-token").isPresent());
            verify(sessionStarter).startWithToken(null, "reset-token");
        }

        @Test
        @DisplayName("si el token no es válido no responde sesión")
        void tokenInvalido() {
            when(tokenVerifier.userFrom("malo")).thenReturn(Optional.empty());

            assertTrue(resetPassword.openTemporalSession("malo").isEmpty());
            verifyNoInteractions(sessionService, sessionStarter);
        }

        @Test
        @DisplayName("si el token ya está en una sesión cerrada no responde sesión")
        void tokenYaUsado() {
            when(tokenVerifier.userFrom("reset-token")).thenReturn(Optional.of(storedUser));
            when(sessionService.isTokenAlreadyUsed("reset-token")).thenReturn(true);

            assertTrue(resetPassword.openTemporalSession("reset-token").isEmpty());
            verify(sessionStarter, never()).startWithToken(any(), any());
        }
    }
}
