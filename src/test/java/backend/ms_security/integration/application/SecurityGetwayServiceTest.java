package backend.ms_security.integration.application;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Caracterización de SecurityGetwayService (ADR-005): lo que hay detrás de las rutas que usa ms-clasificator.
 */
@ExtendWith(MockitoExtension.class)
class SecurityGetwayServiceTest {

    private static final String PATIENT_ROLE_ID = "6a0b6a301041bc61dc39cbf5";
    private static final String DOCTOR_ROLE_ID = "6a0b69f11041bc61dc39cbf4";

    @Mock private UserService userService;
    @Mock private UserRoleService userRoleService;
    @InjectMocks private SecurityGetwayService gatewayService;

    private final User user = new User("u-1", "Ana", "ana@test.local", "hash");

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(gatewayService, "DEFAULT_PATIENT_ID", PATIENT_ROLE_ID);
        ReflectionTestUtils.setField(gatewayService, "DEFAULT_DOCTOR_ID", DOCTOR_ROLE_ID);
    }

    @Nested
    @DisplayName("assignDefaultRole")
    class AssignDefaultRole {

        @Test
        @DisplayName("\"doctor\" y \"patient\" se resuelven al ObjectId de la configuración (sin distinguir mayúsculas)")
        void resuelveClaves() {
            when(userService.findById("u-1")).thenReturn(ApiResponse.success(user, ""));
            UserRole assigned = new UserRole(user, new Role(DOCTOR_ROLE_ID, "Doctor", ""));
            when(userRoleService.addUserRole("u-1", DOCTOR_ROLE_ID)).thenReturn(ApiResponse.success(assigned, "ok"));
            when(userRoleService.addUserRole("u-1", PATIENT_ROLE_ID)).thenReturn(ApiResponse.success(assigned, "ok"));

            assertTrue(gatewayService.assignDefaultRole("u-1", "DOCTOR").isSuccess());
            assertTrue(gatewayService.assignDefaultRole("u-1", "patient").isSuccess());
        }

        @Test
        @DisplayName("cualquier otra clave (por ejemplo admin) responde \"Rol no permitido\"")
        void claveNoPermitida() {
            when(userService.findById("u-1")).thenReturn(ApiResponse.success(user, ""));

            ApiResponse<UserRole> response = gatewayService.assignDefaultRole("u-1", "admin");

            assertFalse(response.isSuccess());
            assertEquals("Rol no permitido", response.getMessage());
            verifyNoInteractions(userRoleService);
        }

        @Test
        @DisplayName("usuario inexistente responde \"Usuario no encontrado\"")
        void usuarioInexistente() {
            when(userService.findById("x")).thenReturn(ApiResponse.error("Usuario no encontrado"));

            assertEquals("Usuario no encontrado", gatewayService.assignDefaultRole("x", "doctor").getMessage());
            verifyNoInteractions(userRoleService);
        }

        @Test
        @DisplayName("si el rol ya estaba asignado devuelve el error de UserRoleService")
        void yaAsignado() {
            when(userService.findById("u-1")).thenReturn(ApiResponse.success(user, ""));
            when(userRoleService.addUserRole(anyString(), anyString())).thenReturn(ApiResponse.error("El usuario ya tiene asignado este rol"));

            assertEquals("El usuario ya tiene asignado este rol", gatewayService.assignDefaultRole("u-1", "doctor").getMessage());
        }
    }

    @Nested
    @DisplayName("consultas de usuario")
    class Consultas {

        @Test
        @DisplayName("nombre y correo por id, o null si no existe")
        void nombreYCorreo() {
            when(userService.findById("u-1")).thenReturn(ApiResponse.success(user, ""));
            when(userService.findById("x")).thenReturn(ApiResponse.error("Usuario no encontrado"));

            assertEquals("Ana", gatewayService.getUserNameById("u-1"));
            assertEquals("ana@test.local", gatewayService.getUserEmailById("u-1"));
            assertNull(gatewayService.getUserNameById("x"));
            assertNull(gatewayService.getUserEmailById("x"));
        }

        @Test
        @DisplayName("existencia por id y por correo")
        void existencia() {
            when(userService.existUserById("u-1")).thenReturn(true);
            when(userService.findByEmail("ana@test.local")).thenReturn(ApiResponse.success(user, ""));
            when(userService.findByEmail("otro@test.local")).thenReturn(ApiResponse.error("Usuario no encontrado"));

            assertTrue(gatewayService.existUserById("u-1"));
            assertTrue(gatewayService.existUserByEmail("ana@test.local"));
            assertFalse(gatewayService.existUserByEmail("otro@test.local"));
        }
    }
}
