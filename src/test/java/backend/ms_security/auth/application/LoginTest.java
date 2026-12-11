package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.crypto.Sha256PasswordHasher;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Caracterización del login manual (ADR-005). Usa el Sha256PasswordHasher real para que los casos de contraseña
 * reflejen lo que se guarda de verdad. Antes: SecurityServiceTest.Login.
 */
@ExtendWith(MockitoExtension.class)
class LoginTest {

    private static final String EMAIL = "ana@test.local";

    @Mock private CaptchaVerifier captchaVerifier;
    @Mock private UserRepository userRepository;
    @Spy  private Sha256PasswordHasher passwordHasher = new Sha256PasswordHasher();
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

        Session result = login.login(EMAIL, "Clave123", "captcha").orElseThrow();

        assertEquals("s-1", result.getId());
        assertEquals("NOT DEFINED", result.getToken());
        assertEquals("ON VALIDATION", result.getCode2FA());
        assertFalse(result.isActive());
        assertNull(result.getUser());
        verify(notificationSender).send(eq(EMAIL), contains("001234"));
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
    }

    @Test
    @DisplayName("BUG CONOCIDO S-7: un usuario OAuth entra por login manual con la contraseña \"OAUTH_USER\"")
    void usuarioOAuthConContrasenaFija() {
        User oauthUser = new User("u-1", "Ana", EMAIL, passwordHasher.hash("OAUTH_USER"));
        when(captchaVerifier.verify("captcha")).thenReturn(true);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(oauthUser));
        stubPendingSession(oauthUser);

        assertTrue(login.login(EMAIL, "OAUTH_USER", "captcha").isPresent());
        verify(notificationSender).send(eq(EMAIL), contains("001234"));
    }
}
