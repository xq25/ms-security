package backend.ms_security.access.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertConflict;
import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de UserRoleService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class UserRoleServiceTest {

    @Mock private UserRoleRepository userRoleRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private UserRoleService userRoleService;

    private final User user = new User("u-1", "Ana", "ana@test.local", "hash");
    private final Role role = new Role("r-1", "doctor", "");

    @Test
    @DisplayName("roles de un usuario y usuarios de un rol; error si no existen")
    void consultas() {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(userRepository.findById("x")).thenReturn(Optional.empty());
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(roleRepository.findById("y")).thenReturn(Optional.empty());
        when(userRoleRepository.findByUserId("u-1")).thenReturn(List.of(new UserRole(user, role)));
        when(userRoleRepository.findByRoleId("r-1")).thenReturn(List.of(new UserRole(user, role)));

        assertEquals(1, userRoleService.getRolesByUser("u-1").size());
        assertNotFound("Usuario no encontrado", () -> userRoleService.getRolesByUser("x"));
        assertEquals(1, userRoleService.getUsersByRole("r-1").size());
        assertNotFound("Rol no encontrado", () -> userRoleService.getUsersByRole("y"));
    }

    @Test
    @DisplayName("addUserRole asigna el rol")
    void asigna() {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(userRoleRepository.findByUserIdAndRoleId("u-1", "r-1")).thenReturn(Optional.ofNullable(null));
        when(userRoleRepository.save(any(UserRole.class))).thenAnswer(inv -> inv.getArgument(0));

        UserRole response = userRoleService.addUserRole("u-1", "r-1");

        assertSame(user, response.getUser());
        assertSame(role, response.getRole());
    }

    @Test
    @DisplayName("addUserRole rechaza usuario o rol inexistente y rol repetido")
    void errores() {
        when(userRepository.findById("x")).thenReturn(Optional.empty());
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(roleRepository.findById("y")).thenReturn(Optional.empty());
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(userRoleRepository.findByUserIdAndRoleId("u-1", "r-1")).thenReturn(Optional.ofNullable(new UserRole(user, role)));

        assertNotFound("Usuario no encontrado con ID: x", () -> userRoleService.addUserRole("x", "r-1"));
        assertNotFound("Rol no encontrado con ID: y", () -> userRoleService.addUserRole("u-1", "y"));
        assertConflict("El usuario ya tiene asignado este rol", () -> userRoleService.addUserRole("u-1", "r-1"));
        verify(userRoleRepository, never()).save(any());
    }

    @Test
    @DisplayName("removeUserRole borra la relación o responde error")
    void remove() {
        UserRole ur = new UserRole(user, role);
        when(userRoleRepository.findById("ur-1")).thenReturn(Optional.of(ur));
        when(userRoleRepository.findById("x")).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> userRoleService.removeUserRole("ur-1"));
        verify(userRoleRepository).delete(ur);
        assertNotFound("Relación usuario-rol no encontrada", () -> userRoleService.removeUserRole("x"));
    }
}
