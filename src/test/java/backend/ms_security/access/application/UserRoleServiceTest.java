package backend.ms_security.access.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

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
        when(userRoleRepository.getRolesByUser("u-1")).thenReturn(List.of(new UserRole(user, role)));
        when(userRoleRepository.getUsersByRole("r-1")).thenReturn(List.of(new UserRole(user, role)));

        assertEquals(1, userRoleService.getRolesByUser("u-1").getData().size());
        assertEquals("Usuario no encontrado", userRoleService.getRolesByUser("x").getMessage());
        assertEquals(1, userRoleService.getUsersByRole("r-1").getData().size());
        assertEquals("Rol no encontrado", userRoleService.getUsersByRole("y").getMessage());
    }

    @Test
    @DisplayName("addUserRole asigna el rol")
    void asigna() {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(userRoleRepository.getByUserIdAndRoleId("u-1", "r-1")).thenReturn(null);
        when(userRoleRepository.save(any(UserRole.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiResponse<UserRole> response = userRoleService.addUserRole("u-1", "r-1");

        assertEquals("Rol asignado al usuario correctamente", response.getMessage());
        assertSame(user, response.getData().getUser());
        assertSame(role, response.getData().getRole());
    }

    @Test
    @DisplayName("addUserRole rechaza usuario o rol inexistente y rol repetido")
    void errores() {
        when(userRepository.findById("x")).thenReturn(Optional.empty());
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(roleRepository.findById("y")).thenReturn(Optional.empty());
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(userRoleRepository.getByUserIdAndRoleId("u-1", "r-1")).thenReturn(new UserRole(user, role));

        assertEquals("Usuario no encontrado con ID: x", userRoleService.addUserRole("x", "r-1").getMessage());
        assertEquals("Rol no encontrado con ID: y", userRoleService.addUserRole("u-1", "y").getMessage());
        assertEquals("El usuario ya tiene asignado este rol", userRoleService.addUserRole("u-1", "r-1").getMessage());
        verify(userRoleRepository, never()).save(any());
    }

    @Test
    @DisplayName("removeUserRole borra la relación o responde error")
    void remove() {
        UserRole ur = new UserRole(user, role);
        when(userRoleRepository.findById("ur-1")).thenReturn(Optional.of(ur));
        when(userRoleRepository.findById("x")).thenReturn(Optional.empty());

        assertEquals("Rol removido del usuario correctamente", userRoleService.removeUserRole("ur-1").getMessage());
        verify(userRoleRepository).delete(ur);
        assertEquals("Relación usuario-rol no encontrada", userRoleService.removeUserRole("x").getMessage());
    }
}
