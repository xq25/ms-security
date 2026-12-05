package backend.ms_security.Services;

import backend.ms_security.Models.*;
import backend.ms_security.Repositories.PermissionRepository;
import backend.ms_security.Repositories.RolePermissionRepository;
import backend.ms_security.Repositories.UserRepository;
import backend.ms_security.Repositories.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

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
}
