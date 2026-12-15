package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.crypto.Pbkdf2PasswordHasher;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.*;

/**
 * Caracterización del login manual (ADR-005). Usa el Pbkdf2PasswordHasher real (pocas iteraciones) para que los casos de contraseña
 * reflejen lo que se guarda de verdad. Antes: SecurityServiceTest.Login.
 */
@ExtendWith(MockitoExtension.class)
class LoginTest {

    private static final String EMAIL = "ana@test.local";

    @Mock private CaptchaVerifier captchaVerifier;
    @Mock private UserRepository userRepository;
    @Spy  private Pbkdf2PasswordHasher passwordHasher = new Pbkdf2PasswordHasher(1_000);
    @Mock private SecondFactorCodeGenerator codeGenerator;
    @Mock private SessionStarter sessionStarter;
    @Mock private NotificationSender notificationSender;

    private Login login;
    private User storedUser;

    @BeforeEach
    void setUp() {
        login = new Login(captchaVerifier, userRepository, passwordHasher, codeGenerator, sessionStarter, notificationSender);
        storedUser = new User("u-1", "Ana", EMAIL, passwordHasher.hash("Clave123"));
    }

    private void stubPendingSession(User user) {
        when(codeGenerator.generate()).thenReturn("001234");
        when(sessionStarter.startPendingSecondFactor(user, "001234"))
                .thenReturn(new Session("s-1", "jwt", null, "001234", user));
    }

    @Test
    @DisplayName("con credenciales correctas crea la sesión pendiente de 2FA, envía el código y responde solo el id")
    void credencialesCorrectas() {
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        stubPendingSession(storedUser);
        when(sessionStarter.secondFactorMinutes()).thenReturn(5L);

        Session result = login.login(EMAIL, "Clave123", "captcha").orElseThrow();

        assertEquals("s-1", result.getId());
        assertEquals("NOT DEFINED", result.getToken());
        assertEquals("ON VALIDATION", result.getCode2FA());
        assertFalse(result.isActive());
        assertNull(result.getUser());
        verify(notificationSender).send(eq(EMAIL), contains("001234"));
        verify(notificationSender).send(eq(EMAIL), contains("expira en 5 minutos"));
    }

    @Test
    @DisplayName("con captcha inválido no responde sesión ni busca al usuario")
    void captchaInvalido() {
        when(captchaVerifier.verify("captcha")).thenReturn(false);

        assertTrue(login.login(EMAIL, "Clave123", "captcha").isEmpty());
        verifyNoInteractions(userRepository, sessionStarter, notificationSender);
    }

    @Test
    @DisplayName("con contraseña incorrecta no responde sesión ni la crea")
    void contrasenaIncorrecta() {
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));

        assertTrue(login.login(EMAIL, "otra", "captcha").isEmpty());
        verifyNoInteractions(sessionStarter, notificationSender);
    }

    @Test
    @DisplayName("si el correo no existe no responde sesión")
    void usuarioInexistente() {
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertTrue(login.login(EMAIL, "Clave123", "captcha").isEmpty());
        verifyNoInteractions(sessionStarter, notificationSender);
        // Igual costo que una contraseña incorrecta: el tiempo no revela si el correo existe (ADR-012).
        verify(passwordHasher).matches(eq("Clave123"), startsWith("pbkdf2-sha256$"));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("ADR-007: si el código no se puede enviar, 503 y la sesión pendiente se borra")
    void correoNoEnviado() {
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        when(codeGenerator.generate()).thenReturn("001234");
        Session pending = new Session("s-1", "jwt", null, "001234", storedUser);
        when(sessionStarter.startPendingSecondFactor(storedUser, "001234")).thenReturn(pending);
        doThrow(new ExternalServiceException("No fue posible enviar el correo. Intenta más tarde."))
                .when(notificationSender).send(eq(EMAIL), anyString());

        assertUnavailable("No fue posible enviar el código de verificación. Intenta más tarde.",
                () -> login.login(EMAIL, "Clave123", "captcha"));
        verify(sessionStarter).discard(pending);
    }

    @Test
    @DisplayName("ADR-007: si reCAPTCHA no responde, 503 sin buscar al usuario ni crear sesión")
    void captchaNoDisponible() {
        when(captchaVerifier.verify("captcha")).thenThrow(new ExternalServiceException("captcha caído"));

        assertUnavailable("captcha caído", () -> login.login(EMAIL, "Clave123", "captcha"));
        verifyNoInteractions(userRepository, sessionStarter, notificationSender);
    }

    @Test
    @DisplayName("S-7 corregido: un usuario OAuth viejo (hash de \"OAUTH_USER\") no entra con esa contraseña")
    void usuarioOAuthViejo() {
        for (String stored : new String[] {passwordHasher.hash("OAUTH_USER"), sha256Hex("OAUTH_USER")}) {
            User oauthUser = new User("u-1", "Ana", EMAIL, stored);
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oauthUser));

            assertTrue(login.login(EMAIL, "OAUTH_USER", "captcha").isEmpty());
            assertEquals(stored, oauthUser.getPassword());
        }
        verifyNoInteractions(sessionStarter, notificationSender);
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("S-7: un usuario OAuth nuevo (sin contraseña) no entra por login manual, con ninguna contraseña")
    void usuarioOAuthSinContrasena() {
        User oauthUser = new User("u-1", "Ana", EMAIL, null);
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oauthUser));

        assertTrue(login.login(EMAIL, "OAUTH_USER", "captcha").isEmpty());
        assertTrue(login.login(EMAIL, "", "captcha").isEmpty());
        assertTrue(login.login(EMAIL, null, "captcha").isEmpty());
        verifyNoInteractions(sessionStarter, notificationSender);
        // Mismo costo que una contraseña incorrecta: compara contra el hash de relleno.
        verify(passwordHasher, atLeastOnce()).matches(eq("OAUTH_USER"), startsWith("pbkdf2-sha256$"));
    }

    @Test
    @DisplayName("S-7: si el usuario OAuth pone una contraseña real con \"olvidé mi contraseña\", entra con ella")
    void usuarioOAuthConContrasenaPropia() {
        User oauthUser = new User("u-1", "Ana", EMAIL, passwordHasher.hash("MiClave2026"));
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oauthUser));
        stubPendingSession(oauthUser);

        assertTrue(login.login(EMAIL, "MiClave2026", "captcha").isPresent());
    }

    private static String sha256Hex(String raw) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Nested
    @DisplayName("migración del hash en el login (ADR-012, S-6)")
    class Migration {

        /** SHA-256 sin sal de "Clave123", como los guarda la base actual. */
        private final String legacy = sha256("Clave123");

        private static String sha256(String raw) {
            try {
                byte[] d = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                return java.util.HexFormat.of().formatHex(d);
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }

        @Test
        @DisplayName("con un hash SHA-256 viejo y la contraseña correcta entra y guarda el hash PBKDF2")
        void migraSha256() {
            User oldUser = new User("u-1", "Ana", EMAIL, legacy);
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oldUser));
            stubPendingSession(oldUser);

            assertTrue(login.login(EMAIL, "Clave123", "captcha").isPresent());

            verify(userRepository).save(oldUser);
            assertTrue(oldUser.getPassword().startsWith("pbkdf2-sha256$"));
            assertTrue(passwordHasher.matches("Clave123", oldUser.getPassword()));
        }

        @Test
        @DisplayName("con un hash SHA-256 viejo y la contraseña incorrecta no entra ni toca el hash")
        void sha256Incorrecta() {
            User oldUser = new User("u-1", "Ana", EMAIL, legacy);
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oldUser));

            assertTrue(login.login(EMAIL, "otra", "captcha").isEmpty());

            assertEquals(legacy, oldUser.getPassword());
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("con un hash PBKDF2 actual no vuelve a guardar")
        void pbkdf2Actual() {
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
            stubPendingSession(storedUser);

            assertTrue(login.login(EMAIL, "Clave123", "captcha").isPresent());

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("si no se puede guardar el hash nuevo, el login sigue (se reintenta la próxima vez)")
        void fallaAlGuardar() {
            User oldUser = new User("u-1", "Ana", EMAIL, legacy);
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oldUser));
            when(userRepository.save(oldUser)).thenThrow(new IllegalStateException("Mongo caído"));
            stubPendingSession(oldUser);

            assertTrue(login.login(EMAIL, "Clave123", "captcha").isPresent());
            verify(notificationSender).send(eq(EMAIL), contains("001234"));
        }
    }
}
