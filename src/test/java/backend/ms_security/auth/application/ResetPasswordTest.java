package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.application.port.out.PasswordResetRepository;
import backend.ms_security.auth.domain.PasswordReset;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import backend.ms_security.auth.application.port.out.SessionRepository;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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
    @Mock private SessionRepository sessionRepository;
    @Mock private SessionStarter sessionStarter;
    @Mock private NotificationSender notificationSender;
    @Mock private PasswordResetRepository passwordResetRepository;
    @Mock private PasswordResetSessions passwordResetSessions;

    private ResetPassword resetPassword;
    private User storedUser;

    @BeforeEach
    void setUp() {
        resetPassword = new ResetPassword(userRepository, tokenIssuer, tokenVerifier, sessionRepository, sessionStarter,
                notificationSender, passwordResetRepository, passwordResetSessions, 300_000L, "http://localhost:4200");
        storedUser = new User("u-1", "Ana", EMAIL, "hash");
    }

    @Nested
    @DisplayName("request (enviar el enlace)")
    class Request {

        @Test
        @DisplayName("si el correo existe envía un enlace con un token de alcance password-reset, de rest.expiration ms y con un id de un solo uso")
        void correoExistente() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");

            resetPassword.request(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("?token=reset-token"));
        }

        @Test
        @DisplayName("ADR-018: envía al correo guardado, no al escrito (la búsqueda ignora mayúsculas)")
        void enviaAlCorreoGuardado() {
            when(userRepository.findByEmail("ANA@Test.local")).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");

            resetPassword.request("ANA@Test.local");

            verify(notificationSender).send(eq(EMAIL), anyString());
        }

        @Test
        @DisplayName("B-2 corregido: el enlace usa la URL del front de la configuración (por defecto, localhost:4200)")
        void enlaceDeLaConfiguracion() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");

            resetPassword.request(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("http://localhost:4200/reset-password?token=reset-token"));
        }

        @Test
        @DisplayName("B-2: la URL pública del front se recorta y sin barra final (por ejemplo, la de Docker o producción)")
        void enlaceConOtraUrl() {
            ResetPassword enProduccion = new ResetPassword(userRepository, tokenIssuer, tokenVerifier, sessionRepository,
                    sessionStarter, notificationSender, passwordResetRepository, passwordResetSessions, 300_000L, " https://app.ejemplo.org/ ");
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");

            enProduccion.request(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("https://app.ejemplo.org/reset-password?token=reset-token"));
        }

        @Test
        @DisplayName("ADR-007: si el envío falla no lanza error (la respuesta no revela si el correo existe)")
        void envioFallido() {
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");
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

    @Test
    @DisplayName("S-5: cada enlace lleva un id de un solo uso distinto")
    void idsDistintos() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");

        resetPassword.request(EMAIL);
        resetPassword.request(EMAIL);

        ArgumentCaptor<String> ids = ArgumentCaptor.forClass(String.class);
        verify(tokenIssuer, times(2)).issuePasswordResetLink(eq(storedUser), ids.capture(), eq(300_000L));
        assertNotEquals(ids.getAllValues().get(0), ids.getAllValues().get(1));
    }

    @Test
    @DisplayName("ADR-025: cada enlace nuevo reemplaza al vigente del usuario, con su id y su vencimiento")
    void reemplazaElVigente() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        when(tokenIssuer.issuePasswordResetLink(eq(storedUser), anyString(), eq(300_000L))).thenReturn("reset-token");
        long antes = System.currentTimeMillis();

        resetPassword.request(EMAIL);

        ArgumentCaptor<String> id = ArgumentCaptor.forClass(String.class);
        verify(tokenIssuer).issuePasswordResetLink(eq(storedUser), id.capture(), eq(300_000L));
        ArgumentCaptor<PasswordReset> guardado = ArgumentCaptor.forClass(PasswordReset.class);
        verify(passwordResetRepository).replace(guardado.capture());
        verify(passwordResetSessions).closeAllOf("u-1"); // pedir otro enlace cierra las sesiones de cambio abiertas
        assertEquals("u-1", guardado.getValue().getUserId());
        assertEquals(id.getValue(), guardado.getValue().getResetId());
        assertTrue(guardado.getValue().getExpiration().getTime() >= antes + 300_000L);
    }

    @Test
    @DisplayName("ADR-025: si el correo no existe no guarda ningún enlace")
    void sinUsuarioNoGuarda() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        resetPassword.request(EMAIL);

        verifyNoInteractions(passwordResetRepository);
    }

    @Nested
    @DisplayName("openTemporalSession (abrir sesión con el token del enlace)")
    class OpenTemporalSession {

        private void enlaceValido() {
            when(tokenVerifier.passwordResetIdFrom("reset-token")).thenReturn(Optional.of("jti-1"));
            when(tokenVerifier.userFrom("reset-token")).thenReturn(Optional.of(new User("u-1", "Ana", EMAIL, null)));
        }

        @Test
        @DisplayName("S-5 corregido: abre una sesión de recuperar contraseña con el id del enlace, no una sesión completa")
        void sesionLimitada() {
            enlaceValido();
            when(sessionRepository.existsByResetTokenId("jti-1")).thenReturn(false);
            when(passwordResetRepository.consume("u-1", "jti-1")).thenReturn(true);
            when(userRepository.findById("u-1")).thenReturn(Optional.of(storedUser));
            Session session = new Session("s-1", "token-de-reset", null, null, storedUser);
            when(sessionStarter.startPasswordReset(storedUser, "jti-1", 300_000L)).thenReturn(session);

            assertSame(session, resetPassword.openTemporalSession("reset-token").orElseThrow());
            // ADR-025: antes de abrir la nueva, cierra las otras sesiones de cambio del usuario
            InOrder orden = inOrder(passwordResetSessions, sessionStarter);
            orden.verify(passwordResetSessions).closeAllOf("u-1");
            orden.verify(sessionStarter).startPasswordReset(storedUser, "jti-1", 300_000L);
        }

        @Test
        @DisplayName("S-5 corregido: el enlace sirve una sola vez")
        void enlaceYaUsado() {
            enlaceValido();
            when(sessionRepository.existsByResetTokenId("jti-1")).thenReturn(true);

            assertTrue(resetPassword.openTemporalSession("reset-token").isEmpty());
            verifyNoInteractions(sessionStarter);
        }

        @Test
        @DisplayName("ADR-025: un enlace que ya no es el vigente (se pidió otro, ya se abrió o la contraseña cambió) no abre nada")
        void enlaceReemplazado() {
            enlaceValido();
            when(sessionRepository.existsByResetTokenId("jti-1")).thenReturn(false);
            when(passwordResetRepository.consume("u-1", "jti-1")).thenReturn(false);

            assertTrue(resetPassword.openTemporalSession("reset-token").isEmpty());
            verifyNoInteractions(sessionStarter, passwordResetSessions);
        }

        @Test
        @DisplayName("si el usuario del token ya no existe no responde sesión")
        void usuarioBorrado() {
            enlaceValido();
            when(sessionRepository.existsByResetTokenId("jti-1")).thenReturn(false);
            when(passwordResetRepository.consume("u-1", "jti-1")).thenReturn(true);
            when(userRepository.findById("u-1")).thenReturn(Optional.empty());

            assertTrue(resetPassword.openTemporalSession("reset-token").isEmpty());
            verifyNoInteractions(sessionStarter);
        }

        @Test
        @DisplayName("un token que no es de recuperar contraseña (por ejemplo, el de una sesión) no abre nada")
        void otroAlcance() {
            when(tokenVerifier.passwordResetIdFrom("token-de-sesion")).thenReturn(Optional.empty());
            when(tokenVerifier.userFrom("token-de-sesion")).thenReturn(Optional.of(storedUser));

            assertTrue(resetPassword.openTemporalSession("token-de-sesion").isEmpty());
            verifyNoInteractions(sessionRepository, sessionStarter);
        }

        @Test
        @DisplayName("si el token no es válido no responde sesión")
        void tokenInvalido() {
            when(tokenVerifier.passwordResetIdFrom("malo")).thenReturn(Optional.empty());
            when(tokenVerifier.userFrom("malo")).thenReturn(Optional.empty());

            assertTrue(resetPassword.openTemporalSession("malo").isEmpty());
            verifyNoInteractions(sessionRepository, sessionStarter);
        }
    }
}
