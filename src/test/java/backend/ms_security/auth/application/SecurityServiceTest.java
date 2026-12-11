package backend.ms_security.auth.application;

import backend.ms_security.access.application.RoleService;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.application.ValidatorsService;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.infrastructure.crypto.Sha256PasswordHasher;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Caracterización de SecurityService (ADR-005): fija el comportamiento actual, incluidos los hallazgos
 * del plan marcados como BUG CONOCIDO. Usa el Sha256PasswordHasher real para que los casos de
 * contraseña reflejen lo que se guarda de verdad.
 */
@ExtendWith(MockitoExtension.class)
class SecurityServiceTest {

    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String EMAIL = "ana@test.local";
    private static final String TOKEN = "jwt-de-prueba";
    private static final Date EXPIRY = new Date(System.currentTimeMillis() + 3_600_000);

    @Mock private UserService userService;
    @Spy  private Sha256PasswordHasher passwordHasher = new Sha256PasswordHasher();
    @Mock private TokenIssuer tokenIssuer;
    @Mock private TokenVerifier tokenVerifier;
    @Mock private SecondFactorCodeGenerator codeGenerator;
    @Mock private SessionService sessionService;
    @Mock private ExternalIdentityVerifier identityVerifier;
    @Mock private CaptchaVerifier captchaVerifier;
    @Mock private ProfileService profileService;
    @Mock private NotificationSender notificationSender;
    @Mock private ValidatorsService validatorsService;
    @Mock private UserRoleService userRoleService;
    @Mock private RoleService roleService;

    private SecurityService securityService;

    private User storedUser;

    @BeforeEach
    void setUp() {
        securityService = new SecurityService(userService, passwordHasher, tokenIssuer, tokenVerifier, codeGenerator,
                sessionService, identityVerifier, captchaVerifier, profileService, notificationSender, validatorsService,
                userRoleService, roleService, 300_000L, "r-patient");
        storedUser = new User(USER_ID, "Ana", EMAIL, passwordHasher.hash("Clave123"));
    }

    private Session sessionWithId(String id) {
        Session session = new Session();
        session.setId(id);
        return session;
    }

    /** Stubs comunes de "crear sesión para el usuario": token, sesión guardada y sesión releída. */
    private Session stubNewSession(User user) {
        when(tokenIssuer.issue(user)).thenReturn(TOKEN);
        when(tokenVerifier.expirationOf(TOKEN)).thenReturn(Optional.of(EXPIRY));
        when(sessionService.create(any(Session.class))).thenReturn(sessionWithId("s-1"));
        Session reloaded = new Session("s-1", TOKEN, EXPIRY, "NOT-FOUND", user);
        when(sessionService.findById("s-1")).thenReturn(reloaded);
        return reloaded;
    }

    private Session capturedCreatedSession() {
        ArgumentCaptor<Session> captor = ArgumentCaptor.forClass(Session.class);
        verify(sessionService).create(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("register")
    class Register {

        private User newUser;

        @BeforeEach
        void setUp() {
            newUser = new User(null, "Ana", EMAIL, "Clave123");
        }

        private void stubSuccessfulRegister(String roleId, Role role) {
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));
            when(roleService.findById(roleId)).thenReturn(role);
            when(userService.create(newUser)).thenReturn(storedUser);
            when(userRoleService.addUserRole(USER_ID, roleId)).thenReturn(new UserRole(storedUser, role));
            Profile profile = new Profile("pr-1", null, null);
            when(profileService.create(any(Profile.class))).thenReturn(profile);
            stubNewSession(storedUser);
        }

        @Test
        @DisplayName("crea usuario, rol, perfil y sesión, envía bienvenida y responde la sesión")
        void registroCorrecto() {
            stubSuccessfulRegister("r-patient", new Role("r-patient", "Patient", ""));

            ApiResponse<Session> response = securityService.register(newUser);

            assertTrue(response.isSuccess());
            assertEquals("Usuario registrado correctamente con role por defecto", response.getMessage());
            assertEquals("s-1", response.getData().getId());
            verify(userService).addProfile(USER_ID, "pr-1");
            verify(userService).addSession(USER_ID, "s-1");
            verify(notificationSender).send(eq(EMAIL), contains("Gracias por registrarte"));
        }

        @Test
        @DisplayName("S-1 corregido: asigna siempre el rol patient de la configuración (default.role.patient)")
        void asignaSiempreElRolDeLaConfiguracion() {
            stubSuccessfulRegister("r-patient", new Role("r-patient", "Patient", ""));

            ApiResponse<Session> response = securityService.register(newUser);

            assertTrue(response.isSuccess());
            verify(roleService).findById("r-patient");
            verify(userRoleService).addUserRole(USER_ID, "r-patient");
        }

        @Test
        @DisplayName("BUG CONOCIDO S-3: la sesión del registro se crea activa, sin pasar por 2FA")
        void sesionActivaSin2FA() {
            stubSuccessfulRegister("r-patient", new Role("r-patient", "Patient", ""));

            securityService.register(newUser);

            Session created = capturedCreatedSession();
            assertTrue(created.isActive());
            assertEquals(TOKEN, created.getToken());
            assertEquals("NOT-FOUND", created.getCode2FA());
        }

        @Test
        @DisplayName("si el rol de la configuración no existe responde error y no crea el usuario")
        void rolInexistente() {
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));
            when(roleService.findById("r-patient")).thenThrow(new NotFoundException("Rol no encontrado"));

            ApiResponse<Session> response = securityService.register(newUser);

            assertFalse(response.isSuccess());
            assertEquals("No se encontró el rol por defecto con ID: r-patient", response.getMessage());
            verify(userService, never()).create(any());
        }

        @Test
        @DisplayName("si el correo ya existe responde error y no crea nada")
        void correoRepetido() {
            when(userService.findByEmail(EMAIL)).thenReturn(storedUser);
            when(roleService.findById("r-patient")).thenReturn(new Role("r-patient", "Patient", ""));

            ApiResponse<Session> response = securityService.register(newUser);

            assertFalse(response.isSuccess());
            assertEquals("El correo ya está registrado", response.getMessage());
            verify(userService, never()).create(any());
            verifyNoInteractions(sessionService, notificationSender);
        }

        @Test
        @DisplayName("si no se puede asignar el rol responde error, pero el usuario queda creado")
        void falloAlAsignarRol() {
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));
            when(roleService.findById("r-patient")).thenReturn(new Role("r-patient", "Patient", ""));
            when(userService.create(newUser)).thenReturn(storedUser);
            when(userRoleService.addUserRole(USER_ID, "r-patient")).thenThrow(new NotFoundException("El usuario ya tiene asignado este rol"));

            ApiResponse<Session> response = securityService.register(newUser);

            assertFalse(response.isSuccess());
            assertEquals("Usuario registrado pero no se pudo asignar el rol por defecto: El usuario ya tiene asignado este rol",
                    response.getMessage());
            verify(userService).create(newUser);
            verifyNoInteractions(profileService, sessionService);
        }
    }

    @Nested
    @DisplayName("logout")
    class Logout {

        @Test
        @DisplayName("marca la sesión como inactiva a partir de su id")
        void invalidaLaSesion() {
            when(sessionService.invalidateSession("s-1")).thenReturn(true);

            assertTrue(securityService.logout("s-1"));
        }

        @Test
        @DisplayName("devuelve false si la sesión no existe")
        void sesionInexistente() {
            when(sessionService.invalidateSession("s-x")).thenReturn(false);

            assertFalse(securityService.logout("s-x"));
        }
    }

    @Nested
    @DisplayName("login")
    class Login {

        private void stubLoginSession() {
            when(tokenIssuer.issue(storedUser)).thenReturn(TOKEN);
            when(tokenVerifier.expirationOf(TOKEN)).thenReturn(Optional.of(EXPIRY));
            when(codeGenerator.generate()).thenReturn("001234");
            when(sessionService.create(any(Session.class))).thenReturn(sessionWithId("s-1"));
            when(sessionService.findById("s-1")).thenReturn(new Session("s-1", TOKEN, EXPIRY, "001234", storedUser));
        }

        @Test
        @DisplayName("con credenciales correctas crea una sesión inactiva con código 2FA, lo envía por correo y responde solo el id")
        void credencialesCorrectas() {
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(storedUser);
            stubLoginSession();

            Session result = securityService.login(new User(EMAIL, "Clave123"), "captcha");

            assertEquals("s-1", result.getId());
            assertEquals("NOT DEFINED", result.getToken());
            assertEquals("ON VALIDATION", result.getCode2FA());
            assertFalse(result.isActive());
            assertNull(result.getUser());

            Session created = capturedCreatedSession();
            assertFalse(created.isActive());
            assertEquals("001234", created.getCode2FA());
            verify(userService).addSession(USER_ID, "s-1");
            verify(notificationSender).send(eq(EMAIL), contains("001234"));
        }

        @Test
        @DisplayName("con captcha inválido devuelve null sin buscar al usuario")
        void captchaInvalido() {
            when(captchaVerifier.verify("captcha")).thenReturn(false);

            assertNull(securityService.login(new User(EMAIL, "Clave123"), "captcha"));
            verifyNoInteractions(userService, sessionService, notificationSender);
        }

        @Test
        @DisplayName("con contraseña incorrecta devuelve null y no crea sesión")
        void contrasenaIncorrecta() {
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(storedUser);

            assertNull(securityService.login(new User(EMAIL, "otra"), "captcha"));
            verifyNoInteractions(sessionService, notificationSender);
        }

        @Test
        @DisplayName("si el correo no existe devuelve null")
        void usuarioInexistente() {
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));

            assertNull(securityService.login(new User(EMAIL, "Clave123"), "captcha"));
            verifyNoInteractions(sessionService, notificationSender);
        }

        @Test
        @DisplayName("BUG CONOCIDO S-7: un usuario OAuth entra por login manual con la contraseña \"OAUTH_USER\"")
        void usuarioOAuthConContrasenaFija() {
            User oauthUser = new User(USER_ID, "Ana", EMAIL, passwordHasher.hash("OAUTH_USER"));
            storedUser = oauthUser;
            when(captchaVerifier.verify("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(oauthUser);
            stubLoginSession();

            Session result = securityService.login(new User(EMAIL, "OAUTH_USER"), "captcha");

            assertNotNull(result);
            verify(notificationSender).send(eq(EMAIL), contains("001234"));
        }
    }

    @Nested
    @DisplayName("loginOAuth (Google, GitHub, Microsoft)")
    class LoginOAuth {

        private ExternalIdentity identity() {
            return new ExternalIdentity(EMAIL, "Ana");
        }

        @Test
        @DisplayName("con token de Firebase inválido devuelve null")
        void tokenInvalido() {
            when(identityVerifier.verify("id-token")).thenReturn(Optional.empty());

            assertNull(securityService.loginOAuthGoogle("id-token"));
            verifyNoInteractions(userService, sessionService);
        }

        @Test
        @DisplayName("usuario existente: no lo crea y devuelve una sesión activa, sin 2FA")
        void usuarioExistente() {
            ExternalIdentity token = identity();
            when(identityVerifier.verify("id-token")).thenReturn(Optional.of(token));
            when(userService.findByEmail(EMAIL)).thenReturn(storedUser);
            Session reloaded = stubNewSession(storedUser);

            Session result = securityService.loginOAuthGithub("id-token");

            assertSame(reloaded, result);
            assertTrue(capturedCreatedSession().isActive());
            verify(userService, never()).create(any());
            verifyNoInteractions(notificationSender);
        }

        @Test
        @DisplayName("BUG CONOCIDO S-7: usuario nuevo se crea con la contraseña \"OAUTH_USER\" y un perfil vacío")
        void usuarioNuevo() {
            ExternalIdentity token = identity();
            when(identityVerifier.verify("id-token")).thenReturn(Optional.of(token));
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));
            when(userService.create(any(User.class))).thenReturn(storedUser);
            when(profileService.create(any(Profile.class))).thenReturn(new Profile("pr-1", null, null));
            stubNewSession(storedUser);

            securityService.loginOAuthMicrosoft("id-token");

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userService).create(captor.capture());
            assertEquals(EMAIL, captor.getValue().getEmail());
            assertEquals("Ana", captor.getValue().getName());
            assertEquals("OAUTH_USER", captor.getValue().getPassword());
            verify(userService).addProfile(USER_ID, "pr-1");
        }

        @Test
        @DisplayName("si Firebase no trae nombre usa el correo como nombre")
        void sinNombre() {
            ExternalIdentity token = new ExternalIdentity(EMAIL, null);
            when(identityVerifier.verify("id-token")).thenReturn(Optional.of(token));
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));
            when(userService.create(any(User.class))).thenReturn(storedUser);
            when(profileService.create(any(Profile.class))).thenReturn(new Profile("pr-1", null, null));
            stubNewSession(storedUser);

            securityService.loginOAuthGoogle("id-token");

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userService).create(captor.capture());
            assertEquals(EMAIL, captor.getValue().getName());
        }
    }

    @Nested
    @DisplayName("resetPassword")
    class ResetPassword {

        @Test
        @DisplayName("si el correo existe envía un enlace con un token temporal de rest.expiration ms")
        void correoExistente() {
            when(userService.findByEmail(EMAIL)).thenReturn(storedUser);
            when(tokenIssuer.issueTemporal(storedUser, 300_000L)).thenReturn("reset-token");

            securityService.resetPassword(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("?token=reset-token"));
        }

        @Test
        @DisplayName("BUG CONOCIDO B-2: el enlace apunta siempre a http://localhost:4200")
        void enlaceFijoALocalhost() {
            when(userService.findByEmail(EMAIL)).thenReturn(storedUser);
            when(tokenIssuer.issueTemporal(storedUser, 300_000L)).thenReturn("reset-token");

            securityService.resetPassword(EMAIL);

            verify(notificationSender).send(eq(EMAIL), contains("http://localhost:4200/reset-password?token=reset-token"));
        }

        @Test
        @DisplayName("si el correo no existe no envía nada")
        void correoInexistente() {
            when(userService.findByEmail(EMAIL)).thenThrow(new NotFoundException("Usuario no encontrado"));

            securityService.resetPassword(EMAIL);

            verifyNoInteractions(tokenIssuer, notificationSender);
        }
    }

    @Nested
    @DisplayName("getTemporalSession")
    class GetTemporalSession {

        @Test
        @DisplayName("BUG CONOCIDO S-5: convierte el token del correo en una sesión activa y completa del usuario")
        void sesionCompleta() {
            when(tokenVerifier.userFrom("reset-token")).thenReturn(Optional.of(storedUser));
            when(tokenVerifier.expirationOf("reset-token")).thenReturn(Optional.of(EXPIRY));
            when(sessionService.isTokenAlreadyUsed("reset-token")).thenReturn(false);
            when(sessionService.create(any(Session.class))).thenReturn(sessionWithId("s-1"));
            Session reloaded = new Session("s-1", "reset-token", EXPIRY, "NOT-FOUND", storedUser);
            when(sessionService.findById("s-1")).thenReturn(reloaded);

            Session result = securityService.getTemporalSession("reset-token");

            assertSame(reloaded, result);
            Session created = capturedCreatedSession();
            // Activa: no cuenta como "usada" para isTokenAlreadyUsed, que solo busca sesiones inactivas.
            assertTrue(created.isActive());
            assertEquals("reset-token", created.getToken());
            verify(userService).addSession(USER_ID, "s-1");
        }

        @Test
        @DisplayName("si el token no es válido devuelve null")
        void tokenInvalido() {
            when(tokenVerifier.userFrom("malo")).thenReturn(Optional.empty());

            assertNull(securityService.getTemporalSession("malo"));
            verifyNoInteractions(sessionService);
        }

        @Test
        @DisplayName("si el token ya está en una sesión cerrada devuelve null")
        void tokenYaUsado() {
            when(tokenVerifier.userFrom("reset-token")).thenReturn(Optional.of(storedUser));
            when(tokenVerifier.expirationOf("reset-token")).thenReturn(Optional.of(EXPIRY));
            when(sessionService.isTokenAlreadyUsed("reset-token")).thenReturn(true);

            assertNull(securityService.getTemporalSession("reset-token"));
            verify(sessionService, never()).create(any());
        }
    }

    @Nested
    @DisplayName("validatecode2FA")
    class ValidateCode2FA {

        private Session pendingSession(Date expiration) {
            Session session = new Session("s-1", TOKEN, expiration, "001234", storedUser);
            session.setActive(false);
            return session;
        }

        @Test
        @DisplayName("con el código correcto activa la sesión y la devuelve")
        void codigoCorrecto() {
            Session pending = pendingSession(EXPIRY);
            when(sessionService.findById("s-1")).thenReturn(pending);
            when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> inv.getArgument(1));

            Session result = securityService.validatecode2FA("001234", "s-1");

            assertTrue(result.isActive());
            assertEquals(TOKEN, result.getToken());
        }

        @Test
        @DisplayName("con código incorrecto devuelve null y no actualiza")
        void codigoIncorrecto() {
            when(sessionService.findById("s-1")).thenReturn(pendingSession(EXPIRY));

            assertNull(securityService.validatecode2FA("999999", "s-1"));
            verify(sessionService, never()).update(anyString(), any());
        }

        @Test
        @DisplayName("si la sesión no existe devuelve null")
        void sesionInexistente() {
            when(sessionService.findById("s-x")).thenThrow(new NotFoundException("Sesión no encontrada"));

            assertNull(securityService.validatecode2FA("001234", "s-x"));
        }

        @Test
        @DisplayName("BUG CONOCIDO S-4: no comprueba vencimiento: acepta el código de una sesión vencida")
        void aceptaSesionVencida() {
            Session expired = pendingSession(new Date(System.currentTimeMillis() - 3_600_000));
            when(sessionService.findById("s-1")).thenReturn(expired);
            when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> inv.getArgument(1));

            assertNotNull(securityService.validatecode2FA("001234", "s-1"));
        }

        @Test
        @DisplayName("BUG CONOCIDO S-4: no limita intentos: después de varios fallos el código correcto sigue sirviendo")
        void sinLimiteDeIntentos() {
            Session pending = pendingSession(EXPIRY);
            when(sessionService.findById("s-1")).thenReturn(pending);
            when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> inv.getArgument(1));

            for (int i = 0; i < 20; i++) {
                assertNull(securityService.validatecode2FA(String.format("%06d", 5000 + i), "s-1"));
            }
            assertNotNull(securityService.validatecode2FA("001234", "s-1"));
        }
    }

    @Nested
    @DisplayName("permissionsValidation")
    class PermissionsValidation {

        private final HttpServletRequest request = new MockHttpServletRequest();

        private Permission permission() {
            Permission permission = new Permission();
            permission.setUrl("/api/patients/12");
            return permission;
        }

        @Test
        @DisplayName("permitido: success=true, data=true")
        void permitido() {
            when(validatorsService.validationRolePermission(request, "/api/patients/12", null)).thenReturn(ValidationResult.SUCCESS);

            ApiResponse<Boolean> response = securityService.permissionsValidation(request, permission());

            assertTrue(response.isSuccess());
            assertTrue(response.getData());
            assertEquals("Permiso concedido", response.getMessage());
        }

        @Test
        @DisplayName("denegado: success=true, data=false")
        void denegado() {
            when(validatorsService.validationRolePermission(request, "/api/patients/12", null)).thenReturn(ValidationResult.PERMISSION_DENIED);

            ApiResponse<Boolean> response = securityService.permissionsValidation(request, permission());

            assertTrue(response.isSuccess());
            assertFalse(response.getData());
            assertEquals("Permiso denegado", response.getMessage());
        }

        @Test
        @DisplayName("token inválido: success=true, data=false")
        void tokenInvalido() {
            when(validatorsService.validationRolePermission(request, "/api/patients/12", null)).thenReturn(ValidationResult.INVALID_TOKEN);

            ApiResponse<Boolean> response = securityService.permissionsValidation(request, permission());

            assertTrue(response.isSuccess());
            assertFalse(response.getData());
            assertEquals("Token inválido o usuario no encontrado", response.getMessage());
        }
    }
}
