package backend.ms_security.auth.application;

import backend.ms_security.access.application.RoleService;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.application.ValidatorsService;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.captcha.CaptchaService;
import backend.ms_security.auth.infrastructure.crypto.EncryptionService;
import backend.ms_security.auth.infrastructure.firebase.FirebaseAuthService;
import backend.ms_security.auth.infrastructure.jwt.JwtService;
import backend.ms_security.auth.infrastructure.notification.NotificationService;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import com.google.firebase.auth.FirebaseToken;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Caracterización de SecurityService (ADR-005): fija el comportamiento actual, incluidos los hallazgos
 * del plan marcados como BUG CONOCIDO. Usa el EncryptionService real (SHA-256) para que los casos de
 * contraseña reflejen lo que se guarda de verdad.
 */
@ExtendWith(MockitoExtension.class)
class SecurityServiceTest {

    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String EMAIL = "ana@test.local";
    private static final String TOKEN = "jwt-de-prueba";
    private static final Date EXPIRY = new Date(System.currentTimeMillis() + 3_600_000);

    @Mock private UserService userService;
    @Spy  private EncryptionService encryptionService = new EncryptionService();
    @Mock private JwtService jwtService;
    @Mock private SessionService sessionService;
    @Mock private FirebaseAuthService firebaseAuthService;
    @Mock private CaptchaService captchaService;
    @Mock private ProfileService profileService;
    @Mock private NotificationService notificationService;
    @Mock private ValidatorsService validatorsService;
    @Mock private UserRoleService userRoleService;
    @Mock private RoleService roleService;

    @InjectMocks private SecurityService securityService;

    private User storedUser;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(securityService, "RESET_TOKEN_EXPIRATION", 300_000L);
        ReflectionTestUtils.setField(securityService, "DEFAULT_PATIENT_ROLE_ID", "r-patient");
        storedUser = new User(USER_ID, "Ana", EMAIL, encryptionService.convertSHA256("Clave123"));
    }

    private Session sessionWithId(String id) {
        Session session = new Session();
        session.setId(id);
        return session;
    }

    /** Stubs comunes de "crear sesión para el usuario": token, sesión guardada y sesión releída. */
    private Session stubNewSession(User user) {
        when(jwtService.generateToken(user)).thenReturn(TOKEN);
        when(jwtService.getExpirationFromToken(TOKEN)).thenReturn(EXPIRY);
        when(sessionService.create(any(Session.class))).thenReturn(ApiResponse.success(sessionWithId("s-1"), ""));
        Session reloaded = new Session("s-1", TOKEN, EXPIRY, "NOT-FOUND", user);
        when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(reloaded, ""));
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
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));
            when(roleService.findById(roleId)).thenReturn(ApiResponse.success(role, ""));
            when(userService.create(newUser)).thenReturn(ApiResponse.success(storedUser, ""));
            when(userRoleService.addUserRole(USER_ID, roleId)).thenReturn(ApiResponse.success(new UserRole(storedUser, role), ""));
            Profile profile = new Profile("pr-1", null, null);
            when(profileService.create(any(Profile.class))).thenReturn(ApiResponse.success(profile, ""));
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
            verify(notificationService).sendEmail(eq(EMAIL), contains("Gracias por registrarte"));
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
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));
            when(roleService.findById("r-patient")).thenReturn(ApiResponse.error("Rol no encontrado"));

            ApiResponse<Session> response = securityService.register(newUser);

            assertFalse(response.isSuccess());
            assertEquals("No se encontró el rol por defecto con ID: r-patient", response.getMessage());
            verify(userService, never()).create(any());
        }

        @Test
        @DisplayName("si el correo ya existe responde error y no crea nada")
        void correoRepetido() {
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(storedUser, ""));
            when(roleService.findById("r-patient")).thenReturn(ApiResponse.success(new Role("r-patient", "Patient", ""), ""));

            ApiResponse<Session> response = securityService.register(newUser);

            assertFalse(response.isSuccess());
            assertEquals("El correo ya está registrado", response.getMessage());
            verify(userService, never()).create(any());
            verifyNoInteractions(sessionService, notificationService);
        }

        @Test
        @DisplayName("si no se puede asignar el rol responde error, pero el usuario queda creado")
        void falloAlAsignarRol() {
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));
            when(roleService.findById("r-patient")).thenReturn(ApiResponse.success(new Role("r-patient", "Patient", ""), ""));
            when(userService.create(newUser)).thenReturn(ApiResponse.success(storedUser, ""));
            when(userRoleService.addUserRole(USER_ID, "r-patient")).thenReturn(ApiResponse.error("El usuario ya tiene asignado este rol"));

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
            when(jwtService.generateToken(storedUser)).thenReturn(TOKEN);
            when(jwtService.getExpirationFromToken(TOKEN)).thenReturn(EXPIRY);
            when(jwtService.generateCode2FA()).thenReturn("001234");
            when(sessionService.create(any(Session.class))).thenReturn(ApiResponse.success(sessionWithId("s-1"), ""));
            when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(new Session("s-1", TOKEN, EXPIRY, "001234", storedUser), ""));
        }

        @Test
        @DisplayName("con credenciales correctas crea una sesión inactiva con código 2FA, lo envía por correo y responde solo el id")
        void credencialesCorrectas() {
            when(captchaService.validate("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(storedUser, ""));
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
            verify(notificationService).sendEmail(eq(EMAIL), contains("001234"));
        }

        @Test
        @DisplayName("con captcha inválido devuelve null sin buscar al usuario")
        void captchaInvalido() {
            when(captchaService.validate("captcha")).thenReturn(false);

            assertNull(securityService.login(new User(EMAIL, "Clave123"), "captcha"));
            verifyNoInteractions(userService, sessionService, notificationService);
        }

        @Test
        @DisplayName("con contraseña incorrecta devuelve null y no crea sesión")
        void contrasenaIncorrecta() {
            when(captchaService.validate("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(storedUser, ""));

            assertNull(securityService.login(new User(EMAIL, "otra"), "captcha"));
            verifyNoInteractions(sessionService, notificationService);
        }

        @Test
        @DisplayName("si el correo no existe devuelve null")
        void usuarioInexistente() {
            when(captchaService.validate("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));

            assertNull(securityService.login(new User(EMAIL, "Clave123"), "captcha"));
            verifyNoInteractions(sessionService, notificationService);
        }

        @Test
        @DisplayName("BUG CONOCIDO S-7: un usuario OAuth entra por login manual con la contraseña \"OAUTH_USER\"")
        void usuarioOAuthConContrasenaFija() {
            User oauthUser = new User(USER_ID, "Ana", EMAIL, encryptionService.convertSHA256("OAUTH_USER"));
            storedUser = oauthUser;
            when(captchaService.validate("captcha")).thenReturn(true);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(oauthUser, ""));
            stubLoginSession();

            Session result = securityService.login(new User(EMAIL, "OAUTH_USER"), "captcha");

            assertNotNull(result);
            verify(notificationService).sendEmail(eq(EMAIL), contains("001234"));
        }
    }

    @Nested
    @DisplayName("loginOAuth (Google, GitHub, Microsoft)")
    class LoginOAuth {

        private FirebaseToken firebaseToken() {
            FirebaseToken token = mock(FirebaseToken.class);
            when(token.getEmail()).thenReturn(EMAIL);
            when(token.getName()).thenReturn("Ana");
            return token;
        }

        @Test
        @DisplayName("con token de Firebase inválido devuelve null")
        void tokenInvalido() {
            when(firebaseAuthService.verifyToken("id-token")).thenReturn(null);

            assertNull(securityService.loginOAuthGoogle("id-token"));
            verifyNoInteractions(userService, sessionService);
        }

        @Test
        @DisplayName("usuario existente: no lo crea y devuelve una sesión activa, sin 2FA")
        void usuarioExistente() {
            FirebaseToken token = firebaseToken();
            when(firebaseAuthService.verifyToken("id-token")).thenReturn(token);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(storedUser, ""));
            Session reloaded = stubNewSession(storedUser);

            Session result = securityService.loginOAuthGithub("id-token");

            assertSame(reloaded, result);
            assertTrue(capturedCreatedSession().isActive());
            verify(userService, never()).create(any());
            verifyNoInteractions(notificationService);
        }

        @Test
        @DisplayName("BUG CONOCIDO S-7: usuario nuevo se crea con la contraseña \"OAUTH_USER\" y un perfil vacío")
        void usuarioNuevo() {
            FirebaseToken token = firebaseToken();
            when(firebaseAuthService.verifyToken("id-token")).thenReturn(token);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));
            when(userService.create(any(User.class))).thenReturn(ApiResponse.success(storedUser, ""));
            when(profileService.create(any(Profile.class))).thenReturn(ApiResponse.success(new Profile("pr-1", null, null), ""));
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
            FirebaseToken token = mock(FirebaseToken.class);
            when(token.getEmail()).thenReturn(EMAIL);
            when(token.getName()).thenReturn(null);
            when(firebaseAuthService.verifyToken("id-token")).thenReturn(token);
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));
            when(userService.create(any(User.class))).thenReturn(ApiResponse.success(storedUser, ""));
            when(profileService.create(any(Profile.class))).thenReturn(ApiResponse.success(new Profile("pr-1", null, null), ""));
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
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(storedUser, ""));
            when(jwtService.generateTemporalToken(storedUser, 300_000L)).thenReturn("reset-token");

            securityService.resetPassword(EMAIL);

            verify(notificationService).sendEmail(eq(EMAIL), contains("?token=reset-token"));
        }

        @Test
        @DisplayName("BUG CONOCIDO B-2: el enlace apunta siempre a http://localhost:4200")
        void enlaceFijoALocalhost() {
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.success(storedUser, ""));
            when(jwtService.generateTemporalToken(storedUser, 300_000L)).thenReturn("reset-token");

            securityService.resetPassword(EMAIL);

            verify(notificationService).sendEmail(eq(EMAIL), contains("http://localhost:4200/reset-password?token=reset-token"));
        }

        @Test
        @DisplayName("si el correo no existe no envía nada")
        void correoInexistente() {
            when(userService.findByEmail(EMAIL)).thenReturn(ApiResponse.error("Usuario no encontrado"));

            securityService.resetPassword(EMAIL);

            verifyNoInteractions(jwtService, notificationService);
        }
    }

    @Nested
    @DisplayName("getTemporalSession")
    class GetTemporalSession {

        @Test
        @DisplayName("BUG CONOCIDO S-5: convierte el token del correo en una sesión activa y completa del usuario")
        void sesionCompleta() {
            when(jwtService.getUserFromToken("reset-token")).thenReturn(storedUser);
            when(jwtService.getExpirationFromToken("reset-token")).thenReturn(EXPIRY);
            when(sessionService.isTokenAlreadyUsed("reset-token")).thenReturn(false);
            when(sessionService.create(any(Session.class))).thenReturn(ApiResponse.success(sessionWithId("s-1"), ""));
            Session reloaded = new Session("s-1", "reset-token", EXPIRY, "NOT-FOUND", storedUser);
            when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(reloaded, ""));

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
            when(jwtService.getUserFromToken("malo")).thenReturn(null);

            assertNull(securityService.getTemporalSession("malo"));
            verifyNoInteractions(sessionService);
        }

        @Test
        @DisplayName("si el token ya está en una sesión cerrada devuelve null")
        void tokenYaUsado() {
            when(jwtService.getUserFromToken("reset-token")).thenReturn(storedUser);
            when(jwtService.getExpirationFromToken("reset-token")).thenReturn(EXPIRY);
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
            when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(pending, ""));
            when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> ApiResponse.success(inv.getArgument(1), ""));

            Session result = securityService.validatecode2FA("001234", "s-1");

            assertTrue(result.isActive());
            assertEquals(TOKEN, result.getToken());
        }

        @Test
        @DisplayName("con código incorrecto devuelve null y no actualiza")
        void codigoIncorrecto() {
            when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(pendingSession(EXPIRY), ""));

            assertNull(securityService.validatecode2FA("999999", "s-1"));
            verify(sessionService, never()).update(anyString(), any());
        }

        @Test
        @DisplayName("si la sesión no existe devuelve null")
        void sesionInexistente() {
            when(sessionService.findById("s-x")).thenReturn(ApiResponse.error("Sesión no encontrada"));

            assertNull(securityService.validatecode2FA("001234", "s-x"));
        }

        @Test
        @DisplayName("BUG CONOCIDO S-4: no comprueba vencimiento: acepta el código de una sesión vencida")
        void aceptaSesionVencida() {
            Session expired = pendingSession(new Date(System.currentTimeMillis() - 3_600_000));
            when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(expired, ""));
            when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> ApiResponse.success(inv.getArgument(1), ""));

            assertNotNull(securityService.validatecode2FA("001234", "s-1"));
        }

        @Test
        @DisplayName("BUG CONOCIDO S-4: no limita intentos: después de varios fallos el código correcto sigue sirviendo")
        void sinLimiteDeIntentos() {
            Session pending = pendingSession(EXPIRY);
            when(sessionService.findById("s-1")).thenReturn(ApiResponse.success(pending, ""));
            when(sessionService.update(eq("s-1"), any(Session.class))).thenAnswer(inv -> ApiResponse.success(inv.getArgument(1), ""));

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
