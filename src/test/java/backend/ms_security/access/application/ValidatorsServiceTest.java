package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.PermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.auth.infrastructure.jwt.JwtService;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Pruebas de la regla de permisos compartida por permissions-validation y authorize (ADR-014).
 */
@ExtendWith(MockitoExtension.class)
class ValidatorsServiceTest {

    private static final String TOKEN = "token-de-prueba";
    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";

    @Mock private JwtService jwtService;
    @Mock private PermissionRepository permissionRepository;
    @Mock private UserRepository userRepository;
    @Mock private RolePermissionRepository rolePermissionRepository;
    @Mock private UserRoleRepository userRoleRepository;

    @InjectMocks private ValidatorsService validatorsService;

    private MockHttpServletRequest request;
    private User user;
    private Role patientRole;
    private Permission permission;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + TOKEN);

        user = new User(USER_ID, "Paciente Prueba", "paciente@test.local", null);
        patientRole = new Role("r-patient", "Patient", "Paciente");
        permission = new Permission();
        permission.setId("p-1");
    }

    private void tokenValido() {
        when(jwtService.validateToken(TOKEN)).thenReturn(true);
        when(jwtService.getUserFromToken(TOKEN)).thenReturn(user);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
    }

    @Test
    void permitido_devuelveSuccessConUsuarioYRoles() {
        tokenValido();
        when(permissionRepository.getPermission("/api/patients/?", "GET")).thenReturn(permission);
        when(userRoleRepository.getRolesByUser(USER_ID)).thenReturn(List.of(new UserRole(user, patientRole)));
        when(rolePermissionRepository.getRolePermission("r-patient", "p-1")).thenReturn(new RolePermission());

        AuthorizationDecision decision = validatorsService.evaluateRolePermission(request, "/api/patients/12", "GET");

        assertEquals(ValidationResult.SUCCESS, decision.getResult());
        assertEquals(USER_ID, decision.getUser().getId());
        assertEquals(List.of("Patient"), decision.getRoleNames());
        // permissions-validation sigue respondiendo lo mismo
        assertEquals(ValidationResult.SUCCESS, validatorsService.validationRolePermission(request, "/api/patients/12", "GET"));
    }

    @Test
    void sinPermiso_devuelveDeniedPeroInformaUsuarioYRoles() {
        tokenValido();
        Role doctorRole = new Role("r-doctor", "Doctor", "Doctor");
        when(permissionRepository.getPermission("/api/users", "GET")).thenReturn(permission);
        when(userRoleRepository.getRolesByUser(USER_ID)).thenReturn(List.of(
                new UserRole(user, patientRole),
                new UserRole(user, doctorRole),
                new UserRole(user, null) // DBRef roto: se ignora
        ));
        when(rolePermissionRepository.getRolePermission(anyString(), anyString())).thenReturn(null);

        AuthorizationDecision decision = validatorsService.evaluateRolePermission(request, "/api/users", "GET");

        assertEquals(ValidationResult.PERMISSION_DENIED, decision.getResult());
        assertEquals(USER_ID, decision.getUser().getId());
        assertEquals(List.of("Patient", "Doctor"), decision.getRoleNames());
    }

    @Test
    void permisoInexistente_devuelveDenied() {
        tokenValido();
        when(permissionRepository.getPermission("/api/no-existe", "GET")).thenReturn(null);
        when(userRoleRepository.getRolesByUser(USER_ID)).thenReturn(List.of(new UserRole(user, patientRole)));

        AuthorizationDecision decision = validatorsService.evaluateRolePermission(request, "/api/no-existe", "GET");

        assertEquals(ValidationResult.PERMISSION_DENIED, decision.getResult());
        assertEquals(List.of("Patient"), decision.getRoleNames());
        verifyNoInteractions(rolePermissionRepository);
    }

    @Test
    void tokenInvalido_devuelveInvalidTokenSinUsuario() {
        when(jwtService.validateToken(TOKEN)).thenReturn(false);
        when(jwtService.getUserFromToken(TOKEN)).thenReturn(null);

        AuthorizationDecision decision = validatorsService.evaluateRolePermission(request, "/api/patients/12", "GET");

        assertEquals(ValidationResult.INVALID_TOKEN, decision.getResult());
        assertNull(decision.getUser());
        assertTrue(decision.getRoleNames().isEmpty());
        verifyNoInteractions(permissionRepository, userRoleRepository, rolePermissionRepository);
    }

    @Test
    void sinHeaderAuthorization_devuelveInvalidToken() {
        AuthorizationDecision decision = validatorsService.evaluateRolePermission(
                new MockHttpServletRequest(), "/api/patients/12", "GET");

        assertEquals(ValidationResult.INVALID_TOKEN, decision.getResult());
        verifyNoInteractions(jwtService);
    }

    // ---- Caracterización de la fase 1 (ADR-005) ----

    @Nested
    @DisplayName("Normalización de la URL (S-11)")
    class NormalizacionDeUrl {

        private void evaluarYVerificar(String url, String permisoBuscado) {
            tokenValido();
            validatorsService.evaluateRolePermission(request, url, "GET");
            verify(permissionRepository).getPermission(permisoBuscado, "GET");
        }

        @Test
        @DisplayName("ObjectIds y números se reemplazan por ?")
        void idsYNumeros() {
            evaluarYVerificar("/api/users/665f1c2a9b1e8a3d4c5b6a71/session/12", "/api/users/?/session/?");
        }

        @Test
        @DisplayName("BUG CONOCIDO S-11: \"me\" no se reemplaza y necesita su propio permiso")
        void meNoSeReemplaza() {
            evaluarYVerificar("/api/medical-images/undianosed/doctor/me/image-type/5",
                    "/api/medical-images/undianosed/doctor/me/image-type/?");
        }

        @Test
        @DisplayName("BUG CONOCIDO S-11: un documento CC10203040 queda CC? (un permiso por tipo de documento)")
        void documentoConPrefijo() {
            evaluarYVerificar("/api/patients/document/CC10203040", "/api/patients/document/CC?");
        }

        @Test
        @DisplayName("BUG CONOCIDO S-11: cualquier número de cualquier segmento se vuelve comodín")
        void numerosQueNoSonIds() {
            evaluarYVerificar("/api/v2/users", "/api/v?/users");
        }
    }

    @Test
    @DisplayName("BUG CONOCIDO S-3: un token válido basta: no se consulta la sesión (ni si se cerró ni si pasó el 2FA)")
    void noConsultaLaSesion() {
        tokenValido();

        User result = validatorsService.getUser(request);

        assertEquals(USER_ID, result.getId());
        verify(jwtService).validateToken(TOKEN);
        verify(jwtService).getUserFromToken(TOKEN);
        verify(userRepository).findById(USER_ID);
        verifyNoMoreInteractions(jwtService, userRepository);
        verifyNoInteractions(permissionRepository, rolePermissionRepository, userRoleRepository);
    }

    @Test
    @DisplayName("token vigente pero de un usuario borrado: no hay usuario")
    void usuarioBorrado() {
        when(jwtService.validateToken(TOKEN)).thenReturn(true);
        when(jwtService.getUserFromToken(TOKEN)).thenReturn(user);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertNull(validatorsService.getUser(request));
    }

    @Test
    @DisplayName("BUG CONOCIDO S-8: imprime en la salida estándar la cabecera Authorization y el token")
    void imprimeElToken() {
        tokenValido();
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            validatorsService.getUser(request);
        } finally {
            System.setOut(original);
        }

        String output = captured.toString(StandardCharsets.UTF_8);
        assertTrue(output.contains("Header Bearer " + TOKEN), output);
        assertTrue(output.contains("Bearer Token: " + TOKEN), output);
    }
}
