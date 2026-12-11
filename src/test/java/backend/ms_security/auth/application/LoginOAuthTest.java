package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Caracterización del login con Google, GitHub o Microsoft (ADR-005). Antes: SecurityServiceTest.LoginOAuth. */
@ExtendWith(MockitoExtension.class)
class LoginOAuthTest {

    private static final String EMAIL = "ana@test.local";

    @Mock private ExternalIdentityVerifier identityVerifier;
    @Mock private UserRepository userRepository;
    @Mock private UserService userService;
    @Mock private ProfileService profileService;
    @Mock private SessionStarter sessionStarter;

    private LoginOAuth loginOAuth;
    private User storedUser;

    @BeforeEach
    void setUp() {
        loginOAuth = new LoginOAuth(identityVerifier, userRepository, userService, profileService, sessionStarter);
        storedUser = new User("u-1", "Ana", EMAIL, "hash");
    }

    private User createdUser() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userService).createWithoutPassword(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("con token del proveedor inválido no responde sesión")
    void tokenInvalido() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.empty());

        assertTrue(loginOAuth.login("id-token").isEmpty());
        verifyNoInteractions(userRepository, userService, sessionStarter);
    }

    @Test
    @DisplayName("usuario existente: no lo crea y devuelve una sesión activa, sin 2FA")
    void usuarioExistente() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, "Ana")));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        Session session = new Session("s-1", "jwt", null, "NOT-FOUND", storedUser);
        when(sessionStarter.startActive(storedUser)).thenReturn(session);

        assertSame(session, loginOAuth.login("id-token").orElseThrow());
        verify(userService, never()).createWithoutPassword(any());
        verify(userService, never()).create(any());
    }

    @Test
    @DisplayName("S-7 corregido: usuario nuevo se crea sin contraseña y con un perfil vacío")
    void usuarioNuevo() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, "Ana")));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(userService.createWithoutPassword(any(User.class))).thenReturn(storedUser);
        when(sessionStarter.startActive(storedUser)).thenReturn(new Session("s-1"));

        loginOAuth.login("id-token");

        User created = createdUser();
        assertEquals(EMAIL, created.getEmail());
        assertEquals("Ana", created.getName());
        assertNull(created.getPassword());
        verify(userService, never()).create(any());
        verify(profileService).createEmptyFor(storedUser);
        verify(sessionStarter).startActive(storedUser);
    }

    @Test
    @DisplayName("si el proveedor no trae nombre usa el correo como nombre")
    void sinNombre() {
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(new ExternalIdentity(EMAIL, null)));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(userService.createWithoutPassword(any(User.class))).thenReturn(storedUser);
        when(sessionStarter.startActive(storedUser)).thenReturn(new Session("s-1"));

        loginOAuth.login("id-token");

        assertEquals(EMAIL, createdUser().getName());
    }
}
