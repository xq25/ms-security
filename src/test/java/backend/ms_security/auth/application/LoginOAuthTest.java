package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Login con Google, GitHub o Microsoft (ADR-005, ADR-027). Antes: SecurityServiceTest.LoginOAuth. */
@ExtendWith(MockitoExtension.class)
class LoginOAuthTest {

    private static final String EMAIL = "ana@test.local";

    @Mock private ExternalIdentityVerifier identityVerifier;
    @Mock private UserRepository userRepository;
    @Mock private RegisterUser registerUser;
    @Mock private SessionStarter sessionStarter;

    private LoginOAuth loginOAuth;
    private User storedUser;

    @BeforeEach
    void setUp() {
        loginOAuth = new LoginOAuth(identityVerifier, userRepository, registerUser, sessionStarter);
        storedUser = new User("u-1", "Ana", EMAIL, "hash");
    }

    @Test
    @DisplayName("con token del proveedor inválido no responde sesión")
    void tokenInvalido() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.empty());

        assertInstanceOf(OAuthLoginResult.Rejected.class, loginOAuth.login("id-token"));
        verifyNoInteractions(userRepository, registerUser, sessionStarter);
    }

    @Test
    @DisplayName("usuario con registro completo: devuelve una sesión activa, sin 2FA")
    void usuarioExistente() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, "Ana")));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        when(registerUser.isPendingExternal(storedUser)).thenReturn(false);
        Session session = new Session("s-1", "jwt", null, "NOT-FOUND", storedUser);
        when(sessionStarter.startActive(storedUser)).thenReturn(session);

        OAuthLoginResult result = loginOAuth.login("id-token");

        assertSame(session, assertInstanceOf(OAuthLoginResult.SignedIn.class, result).session());
    }

    @Test
    @DisplayName("ADR-027: correo no registrado pide completar el registro y no crea nada")
    void usuarioNuevo() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, "Ana")));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        OAuthLoginResult result = loginOAuth.login("id-token");

        OAuthLoginResult.RegistrationRequired pending = assertInstanceOf(OAuthLoginResult.RegistrationRequired.class, result);
        assertEquals(EMAIL, pending.email());
        assertEquals("Ana", pending.name());
        verify(userRepository, never()).save(any());
        verifyNoInteractions(sessionStarter);
    }

    @Test
    @DisplayName("ADR-027: si el proveedor no trae nombre propone el correo como nombre")
    void sinNombre() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, null)));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        OAuthLoginResult result = loginOAuth.login("id-token");

        assertEquals(EMAIL, assertInstanceOf(OAuthLoginResult.RegistrationRequired.class, result).name());
    }

    @Test
    @DisplayName("ADR-027: un usuario de OAuth sin contraseña ni rol (anterior al cambio) también debe completar el registro")
    void usuarioPendiente() {
        User orphan = new User("u-2", "Ana", EMAIL, null);
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, "Ana")));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(orphan));
        when(registerUser.isPendingExternal(orphan)).thenReturn(true);

        assertInstanceOf(OAuthLoginResult.RegistrationRequired.class, loginOAuth.login("id-token"));
        verifyNoInteractions(sessionStarter);
    }
}
