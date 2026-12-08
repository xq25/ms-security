package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Caracterización de RoleService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock private RoleRepository roleRepository;
    @Mock private UserRoleRepository userRoleRepository;
    @Mock private RolePermissionRepository rolePermissionRepository;
    @InjectMocks private RoleService roleService;

    @Test
    @DisplayName("find, findById y no encontrado")
    void consultas() {
        Role admin = new Role("r-admin", "admin", "Administrador");
        when(roleRepository.findAll()).thenReturn(List.of(admin));
        when(roleRepository.findById("r-admin")).thenReturn(Optional.of(admin));
        when(roleRepository.findById("x")).thenReturn(Optional.empty());

        assertEquals("Roles obtenidos correctamente", roleService.find().getMessage());
        assertSame(admin, roleService.findById("r-admin").getData());
        assertEquals("Rol no encontrado", roleService.findById("x").getMessage());
        assertEquals("Rol no encontrado", roleService.update("x", new Role()).getMessage());
        assertEquals("Rol no encontrado", roleService.delete("x").getMessage());
    }

    @Test
    @DisplayName("BUG CONOCIDO S-15: create no impide un nombre repetido (por ejemplo, otro \"admin\")")
    void createSinNombreUnico() {
        Role otroAdmin = new Role(null, "admin", "Duplicado");
        when(roleRepository.save(otroAdmin)).thenReturn(otroAdmin);

        assertTrue(roleService.create(otroAdmin).isSuccess());
        verify(roleRepository, never()).findAll();
    }

    @Test
    @DisplayName("BUG CONOCIDO S-15: update permite renombrar un rol del sistema (admin → ADMIN)")
    void renombrarRolDelSistema() {
        Role admin = new Role("r-admin", "admin", "Administrador");
        when(roleRepository.findById("r-admin")).thenReturn(Optional.of(admin));

        ApiResponse<Role> response = roleService.update("r-admin", new Role(null, "ADMIN", "Renombrado"));

        assertTrue(response.isSuccess());
        assertEquals("ADMIN", admin.getName());
        verify(roleRepository).save(admin);
    }

    @Test
    @DisplayName("BUG CONOCIDO S-15: delete borra un rol del sistema junto con sus asignaciones y permisos")
    void deleteEnCascada() {
        Role admin = new Role("r-admin", "admin", "Administrador");
        List<UserRole> users = List.of(new UserRole(new User(), admin));
        List<RolePermission> permissions = List.of(new RolePermission(admin, new Permission()));
        when(roleRepository.findById("r-admin")).thenReturn(Optional.of(admin));
        when(userRoleRepository.getUsersByRole("r-admin")).thenReturn(users);
        when(rolePermissionRepository.getPermissionsByRole("r-admin")).thenReturn(permissions);

        assertEquals("Rol eliminado correctamente", roleService.delete("r-admin").getMessage());
        verify(userRoleRepository).deleteAll(users);
        verify(rolePermissionRepository).deleteAll(permissions);
        verify(roleRepository).delete(admin);
    }
}
