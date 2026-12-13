package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.support.LogCapture;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Pruebas de la regla de permisos compartida por permissions-validation y authorize (ADR-014).
 */
@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

    private static final String TOKEN = "token-de-prueba";
    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";

    @Mock private TokenVerifier tokenVerifier;
    @Mock private PermissionRepository permissionRepository;
    @Mock private RolePermissionRepository rolePermissionRepository;
    @Mock private UserRoleRepository userRoleRepository;
    @Mock private SessionRepository sessionRepository;

    @InjectMocks private AuthorizationService authorizationService;

    private User user;
    private Role patientRole;
    private Permission permission;

    @BeforeEach
    void setUp() {
        user = new User(USER_ID, "Paciente Prueba", "paciente@test.local", null);
        patientRole = new Role("r-patient", "Patient", "Paciente");
        permission = new Permission();
        permission.setId("p-1");
    }

    private void tokenValido() {
        tokenConSesion(activeSession(TOKEN));
    }

    /** Token con firma válida, del usuario de prueba y con sid "s-1"; la sesión guardada es la que se pasa. */
    private void tokenConSesion(Session stored) {
        when(tokenVerifier.isValid(TOKEN)).thenReturn(true);
        when(tokenVerifier.userFrom(TOKEN)).thenReturn(Optional.of(user));
        when(tokenVerifier.sessionIdFrom(TOKEN)).thenReturn(Optional.of("s-1"));
        when(sessionRepository.findById("s-1")).thenReturn(Optional.ofNullable(stored));
    }

    private Session activeSession(String token) {
        return new Session("s-1", token, new Date(System.currentTimeMillis() + 3_600_000), null, user);
    }

    @Test
    void permitido_devuelveSuccessConUsuarioYRoles() {
        tokenValido();
        permission.setUrl("/api/patients/{id}");
        when(permissionRepository.findByMethod("GET")).thenReturn(List.of(permission));
        when(userRoleRepository.findByUserId(USER_ID)).thenReturn(List.of(new UserRole(user, patientRole)));
        when(rolePermissionRepository.existsByRoleIdsAndPermissionIds(List.of("r-patient"), List.of("p-1"))).thenReturn(true);

        AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/patients/12", "GET");

        assertEquals(ValidationResult.SUCCESS, decision.getResult());
        assertEquals(USER_ID, decision.getUser().getId());
        assertEquals(List.of("Patient"), decision.getRoleNames());
    }

    @Test
    void sinPermiso_devuelveDeniedPeroInformaUsuarioYRoles() {
        tokenValido();
        Role doctorRole = new Role("r-doctor", "Doctor", "Doctor");
        permission.setUrl("/api/users");
        when(permissionRepository.findByMethod("GET")).thenReturn(List.of(permission));
        when(userRoleRepository.findByUserId(USER_ID)).thenReturn(List.of(
                new UserRole(user, patientRole),
                new UserRole(user, doctorRole),
                new UserRole(user, null) // DBRef roto: se ignora
        ));
        when(rolePermissionRepository.existsByRoleIdsAndPermissionIds(anyList(), anyList())).thenReturn(false);

        AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/users", "GET");

        assertEquals(ValidationResult.PERMISSION_DENIED, decision.getResult());
        assertEquals(USER_ID, decision.getUser().getId());
        assertEquals(List.of("Patient", "Doctor"), decision.getRoleNames());
        // R-1: una sola consulta con todos los roles válidos (el DBRef roto no entra)
        verify(rolePermissionRepository).existsByRoleIdsAndPermissionIds(List.of("r-patient", "r-doctor"), List.of("p-1"));
    }

    @Test
    void permisoInexistente_devuelveDenied() {
        tokenValido();
        when(permissionRepository.findByMethod("GET")).thenReturn(List.of());
        when(userRoleRepository.findByUserId(USER_ID)).thenReturn(List.of(new UserRole(user, patientRole)));

        AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/no-existe", "GET");

        assertEquals(ValidationResult.PERMISSION_DENIED, decision.getResult());
        assertEquals(List.of("Patient"), decision.getRoleNames());
        verifyNoInteractions(rolePermissionRepository);
    }

    @Test
    void tokenInvalido_devuelveInvalidTokenSinUsuario() {
        when(tokenVerifier.isValid(TOKEN)).thenReturn(false);

        AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/patients/12", "GET");

        assertEquals(ValidationResult.INVALID_TOKEN, decision.getResult());
        assertNull(decision.getUser());
        assertTrue(decision.getRoleNames().isEmpty());
        verifyNoInteractions(permissionRepository, userRoleRepository, rolePermissionRepository);
    }

    @Test
    void sinToken_devuelveInvalidToken() {
        AuthorizationDecision decision = authorizationService.evaluate(null, "/api/patients/12", "GET");

        assertEquals(ValidationResult.INVALID_TOKEN, decision.getResult());
        verifyNoInteractions(tokenVerifier);
    }

    // ---- Caracterización de la fase 1 (ADR-005) ----

    @Nested
    @DisplayName("Coincidencia por patrón (ADR-013, opción B; S-11 corregido)")
    class CoincidenciaPorPatron {

        private static Permission permiso(String id, String url) {
            Permission p = new Permission();
            p.setId(id);
            p.setUrl(url);
            return p;
        }

        /** Evalúa GET url con esos permisos guardados y devuelve los ids de permiso que coincidieron. */
        @SuppressWarnings("unchecked")
        private List<String> coincidencias(String url, Permission... guardados) {
            tokenValido();
            when(permissionRepository.findByMethod("GET")).thenReturn(List.of(guardados));
            when(userRoleRepository.findByUserId(USER_ID)).thenReturn(List.of(new UserRole(user, patientRole)));
            lenient().when(rolePermissionRepository.existsByRoleIdsAndPermissionIds(anyList(), anyList())).thenReturn(true);
            authorizationService.evaluate(TOKEN, url, "GET");
            var captor = org.mockito.ArgumentCaptor.forClass(List.class);
            verify(rolePermissionRepository, atMostOnce()).existsByRoleIdsAndPermissionIds(anyList(), captor.capture());
            return captor.getAllValues().isEmpty() ? List.of() : (List<String>) captor.getValue();
        }

        @Test
        @DisplayName("un hueco {id} acepta ObjectIds y números")
        void idsYNumeros() {
            assertEquals(List.of("p-1"), coincidencias("/api/users/665f1c2a9b1e8a3d4c5b6a71/session/12",
                    permiso("p-1", "/api/users/{id}/session/{id}")));
        }

        @Test
        @DisplayName("un estándar: ? no es un hueco, ni en el permiso ni en la pregunta (ADR-013)")
        void signoNoEsHueco() {
            assertEquals(List.of(), coincidencias("/api/users/665f1c2a9b1e8a3d4c5b6a71", permiso("p-1", "/api/users/?")));
            assertEquals(List.of(), coincidencias("/api/clinical-records/?", permiso("p-1", "/api/clinical-records/{id}")));
        }

        @Test
        @DisplayName("una palabra no llena un hueco: /api/patients/{id} no da /api/patients/count")
        void countNoEsUnId() {
            assertEquals(List.of("p-2"), coincidencias("/api/patients/count",
                    permiso("p-1", "/api/patients/{id}"), permiso("p-2", "/api/patients/count")));
            assertEquals(List.of(), coincidencias("/api/patients/count", permiso("p-1", "/api/patients/{id}")));
        }

        @Test
        @DisplayName("\"me\" es texto fijo: coincide su permiso y no el de la cola de otro doctor")
        void meEsTextoFijo() {
            assertEquals(List.of("p-me"), coincidencias("/api/medical-images/undianosed/doctor/me/image-type/5",
                    permiso("p-me", "/api/medical-images/undianosed/doctor/me/image-type/{id}"),
                    permiso("p-otro", "/api/medical-images/undianosed/doctor/{id}/image-type/{id}")));
        }

        @Test
        @DisplayName("documento: CC{id} coincide con CC10203040 y no con TI10203040")
        void documentoConPrefijo() {
            assertEquals(List.of("p-cc"), coincidencias("/api/patients/document/CC10203040",
                    permiso("p-cc", "/api/patients/document/CC{id}"), permiso("p-ti", "/api/patients/document/TI{id}")));
        }

        @Test
        @DisplayName("S-11 corregido: un número dentro de un tramo ya no se vuelve comodín")
        void numerosQueNoSonIds() {
            assertEquals(List.of("p-1"), coincidencias("/api/v2/users", permiso("p-1", "/api/v2/users")));
            assertEquals(List.of(), coincidencias("/api/users/email/ana23@x.com", permiso("p-1", "/api/users/email/{id}")));
        }
    }

    @Nested
    @DisplayName("S-3 corregido: el token debe corresponder a una sesión viva (ADR-014)")
    class SesionViva {

        @Test
        @DisplayName("sesión activa con el mismo token: hay usuario (una lectura de sesión por id)")
        void sesionActiva() {
            tokenValido();

            assertEquals(USER_ID, authorizationService.resolveUser(TOKEN).getId());
            verify(sessionRepository).findById("s-1");
            verifyNoInteractions(permissionRepository, rolePermissionRepository, userRoleRepository);
        }

        @Test
        @DisplayName("sesión cerrada (logout): no hay usuario, aunque el token no haya vencido")
        void sesionCerrada() {
            Session closed = activeSession(TOKEN);
            closed.setActive(false);
            tokenConSesion(closed);

            assertNull(authorizationService.resolveUser(TOKEN));
        }

        @Test
        @DisplayName("sesión pendiente de 2FA: el token del login no sirve hasta validar el código")
        void sesionPendiente2FA() {
            Session pending = new Session(TOKEN, new Date(), "123456");
            pending.setId("s-1");
            tokenConSesion(pending);

            assertNull(authorizationService.resolveUser(TOKEN));
        }

        @Test
        @DisplayName("sesión borrada (código vencido, intentos agotados): no hay usuario")
        void sesionBorrada() {
            tokenConSesion(null);

            assertNull(authorizationService.resolveUser(TOKEN));
        }

        @Test
        @DisplayName("la sesión guarda otro token: no hay usuario")
        void otroToken() {
            tokenConSesion(activeSession("otro-token"));

            assertNull(authorizationService.resolveUser(TOKEN));
        }

        @Test
        @DisplayName("token sin sid (emitido antes de esta rama, o el del enlace de reset): no hay usuario")
        void sinSid() {
            when(tokenVerifier.isValid(TOKEN)).thenReturn(true);
            when(tokenVerifier.userFrom(TOKEN)).thenReturn(Optional.of(user));
            when(tokenVerifier.sessionIdFrom(TOKEN)).thenReturn(Optional.empty());

            assertNull(authorizationService.resolveUser(TOKEN));
            verifyNoInteractions(sessionRepository);
        }

        @Test
        @DisplayName("evaluate con sesión cerrada: INVALID_TOKEN (ms-clasificator recibe userId null y responde 401)")
        void evaluateSesionCerrada() {
            Session closed = activeSession(TOKEN);
            closed.setActive(false);
            tokenConSesion(closed);

            AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/users", "GET");

            assertEquals(ValidationResult.INVALID_TOKEN, decision.getResult());
            assertNull(decision.getUser());
        }
    }

    @Nested
    @DisplayName("S-5 corregido: la sesión de recuperar contraseña solo cambia la propia contraseña (ADR-014)")
    class SesionDeReset {

        private void sesionDeReset() {
            Session reset = activeSession(TOKEN);
            reset.setScope(Session.PASSWORD_RESET_SCOPE);
            tokenConSesion(reset);
        }

        @Test
        @DisplayName("PUT /api/users/{propio}/password: SUCCESS sin consultar permisos ni roles, con la sesión y su alcance")
        void propiaContrasena() {
            sesionDeReset();

            AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/users/" + USER_ID + "/password", "PUT");

            assertEquals(ValidationResult.SUCCESS, decision.getResult());
            assertEquals(USER_ID, decision.getUser().getId());
            assertTrue(decision.getRoleNames().isEmpty());
            assertEquals("s-1", decision.getSessionId());
            assertEquals(Session.PASSWORD_RESET_SCOPE, decision.getScope());
            verifyNoInteractions(permissionRepository, rolePermissionRepository, userRoleRepository);
        }

        @Test
        @DisplayName("cualquier otra ruta, la contraseña de otro usuario u otro método: INVALID_TOKEN (401)")
        void otraRuta() {
            sesionDeReset();

            for (String[] request : new String[][] {
                    {"/api/users/" + USER_ID, "GET"},
                    {"/api/users/" + USER_ID, "PUT"},
                    {"/api/users/665f1c2a9b1e8a3d4c5b6a72/password", "PUT"},
                    {"/api/users/" + USER_ID + "/password", "GET"},
                    {"/api/profiles/user/" + USER_ID, "GET"},
                    {"/api/patients", "GET"}}) {
                AuthorizationDecision decision = authorizationService.evaluate(TOKEN, request[0], request[1]);
                assertEquals(ValidationResult.INVALID_TOKEN, decision.getResult(), request[1] + " " + request[0]);
                assertNull(decision.getUser());
            }
            verifyNoInteractions(permissionRepository, rolePermissionRepository, userRoleRepository);
        }
    }

    @Test
    @DisplayName("una sesión completa lleva su id y alcance null en la decisión")
    void sesionCompletaEnLaDecision() {
        tokenValido();
        when(userRoleRepository.findByUserId(USER_ID)).thenReturn(List.of());

        AuthorizationDecision decision = authorizationService.evaluate(TOKEN, "/api/users", "GET");

        assertEquals("s-1", decision.getSessionId());
        assertNull(decision.getScope());
    }

    @Test
    @DisplayName("token vigente con sesión activa, pero de un usuario borrado (la referencia de la sesión queda en null): no hay usuario")
    void usuarioBorrado() {
        Session orphan = activeSession(TOKEN);
        orphan.setUser(null);
        tokenConSesion(orphan);

        assertNull(authorizationService.resolveUser(TOKEN));
    }

    @Test
    @DisplayName("R-1: el usuario sale de la sesión, sin volver a leerlo; si la sesión es de otro usuario, no hay usuario")
    void usuarioDeLaSesion() {
        Session otherUsers = activeSession(TOKEN);
        otherUsers.setUser(new User("665f1c2a9b1e8a3d4c5b6a72", "Otro", "otro@test.local", null));
        tokenConSesion(otherUsers);

        assertNull(authorizationService.resolveUser(TOKEN));
    }

    @Test
    @DisplayName("S-8: no registra el token en ningún nivel")
    void noRegistraElToken() {
        tokenValido();
        try (LogCapture logs = LogCapture.of(AuthorizationService.class)) {
            authorizationService.resolveUser(TOKEN);

            assertFalse(logs.text().isEmpty(), "debe registrar algo para que la prueba tenga sentido");
            assertFalse(logs.text().contains(TOKEN), logs.text());
        }
    }
}
