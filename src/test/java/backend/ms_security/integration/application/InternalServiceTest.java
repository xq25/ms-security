package backend.ms_security.integration.application;

import backend.ms_security.access.application.DefaultRoles;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Caracterización de InternalService (ADR-005): lo que hay detrás de las rutas que usa ms-clasificator.
 * Antes: SecurityGetwayServiceTest.
 */
@ExtendWith(MockitoExtension.class)
class InternalServiceTest {

    private static final String PATIENT_ROLE_ID = "6a0b6a301041bc61dc39cbf5";
    private static final String DOCTOR_ROLE_ID = "6a0b69f11041bc61dc39cbf4";
    private final Role patientRole = new Role(PATIENT_ROLE_ID, "patient", "");
    private final Role doctorRole = new Role(DOCTOR_ROLE_ID, "doctor", "");

    @Mock private RoleRepository roleRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserRoleService userRoleService;
    @Mock private UserRoleRepository userRoleRepository;
    private InternalService internalService;

    private final User user = new User("u-1", "Ana", "ana@test.local", "hash");

    @BeforeEach
    void setUp() {
        internalService = new InternalService(new DefaultRoles(roleRepository, "patient", "doctor"), userRoleRepository, userRepository, userRoleService);
    }

    @Nested
    @DisplayName("assignDefaultRole")
    class AssignDefaultRole {

        @Test
        @DisplayName("ADR-010 §5: \"doctor\" y \"patient\" se resuelven por nombre (sin distinguir mayúsculas) a su id")
        void resuelveClaves() {
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
            when(roleRepository.findByName("doctor")).thenReturn(Optional.of(doctorRole));
            when(roleRepository.findByName("patient")).thenReturn(Optional.of(patientRole));
            UserRole assigned = new UserRole(user, doctorRole);
            when(userRoleService.addUserRole("u-1", DOCTOR_ROLE_ID)).thenReturn(assigned);
            when(userRoleService.addUserRole("u-1", PATIENT_ROLE_ID)).thenReturn(assigned);

            assertSame(assigned, internalService.assignDefaultRole("u-1", "DOCTOR"));
            assertSame(assigned, internalService.assignDefaultRole("u-1", "patient"));
        }

        @Test
        @DisplayName("cualquier otra clave (por ejemplo admin): 400 \"Rol no permitido\"")
        void claveNoPermitida() {
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));

            assertInvalidRequest("Rol no permitido", () -> internalService.assignDefaultRole("u-1", "admin"));
            verifyNoInteractions(userRoleService, roleRepository);
        }

        @Test
        @DisplayName("si el rol por defecto no está en la base: 400 \"Rol no permitido\"")
        void rolAusente() {
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
            when(roleRepository.findByName("doctor")).thenReturn(Optional.empty());

            assertInvalidRequest("Rol no permitido", () -> internalService.assignDefaultRole("u-1", "doctor"));
            verifyNoInteractions(userRoleService);
        }

        @Test
        @DisplayName("ADR-016: idempotente; si ya tiene el rol responde la asignación que existe y no la repite")
        void yaLoTiene() {
            UserRole existing = new UserRole(user, patientRole);
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
            when(roleRepository.findByName("patient")).thenReturn(Optional.of(patientRole));
            when(userRoleRepository.findByUserIdAndRoleId("u-1", PATIENT_ROLE_ID)).thenReturn(Optional.of(existing));

            assertSame(existing, internalService.assignDefaultRole("u-1", "patient"));
            verifyNoInteractions(userRoleService);
        }

        @Test
        @DisplayName("usuario inexistente: 400 \"Usuario no encontrado\"")
        void usuarioInexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertInvalidRequest("Usuario no encontrado", () -> internalService.assignDefaultRole("x", "doctor"));
            verifyNoInteractions(userRoleService);
        }

        @Test
        @DisplayName("si el rol ya estaba asignado: 400 con el mensaje de UserRoleService (el contrato con ms-clasificator responde 400; UserRoleService, 409)")
        void yaAsignado() {
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
            when(roleRepository.findByName("doctor")).thenReturn(Optional.of(doctorRole));
            when(userRoleService.addUserRole(anyString(), anyString()))
                    .thenThrow(new ConflictException("El usuario ya tiene asignado este rol"));

            assertInvalidRequest("El usuario ya tiene asignado este rol",
                    () -> internalService.assignDefaultRole("u-1", "doctor"));
        }
    }

    @Nested
    @DisplayName("consultas de usuario")
    class Consultas {

        @Test
        @DisplayName("nombre y correo por id, o null si no existe")
        void nombreYCorreo() {
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertEquals("Ana", internalService.getUserNameById("u-1"));
            assertEquals("ana@test.local", internalService.getUserEmailById("u-1"));
            assertNull(internalService.getUserNameById("x"));
            assertNull(internalService.getUserEmailById("x"));
        }

        @Test
        @DisplayName("existencia por id y por correo")
        void existencia() {
            when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(user));
            when(userRepository.findByEmail("otro@test.local")).thenReturn(Optional.empty());

            assertTrue(internalService.existUserById("u-1"));
            assertTrue(internalService.existUserByEmail("ana@test.local"));
            assertFalse(internalService.existUserByEmail("otro@test.local"));
        }

        @Test
        @DisplayName("búsqueda por correo")
        void porCorreo() {
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(user));

            assertSame(user, internalService.findUserByEmail("ana@test.local").orElseThrow());
        }
    }
}
