package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.RoleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de RolePermissionService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class RolePermissionServiceTest {

    @Mock private RolePermissionRepository rolePermissionRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PermissionRepository permissionRepository;
    @InjectMocks private RolePermissionService rolePermissionService;

    private final Role role = new Role("r-1", "doctor", "");
    private final Permission permission = PermissionServiceTest.permission("p-1", "/api/patients", "GET");

    @Test
    @DisplayName("consultas por rol y por permiso")
    void consultas() {
        List<RolePermission> list = List.of(new RolePermission(role, permission));
        when(rolePermissionRepository.findByRoleId("r-1")).thenReturn(list);
        when(rolePermissionRepository.findByPermissionId("p-1")).thenReturn(list);

        assertDoesNotThrow(() -> rolePermissionService.getPermissionsByRole("r-1"));
        assertDoesNotThrow(() -> rolePermissionService.getRolesByPermission("p-1"));
    }

    @Test
    @DisplayName("B-3 corregido por el índice rol_permiso_unico: el servicio no consulta antes; la base rechaza el repetido con 409 (IndicesUnicosTest)")
    void asignaSinComprobarDuplicado() {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(permission));
        when(rolePermissionRepository.save(any(RolePermission.class))).thenAnswer(inv -> inv.getArgument(0));

        RolePermission response = rolePermissionService.addRolePermission("r-1", "p-1");

        assertSame(role, response.getRole());
        verify(rolePermissionRepository, never()).findByRoleIdAndPermissionId(any(), any());
    }

    @Test
    @DisplayName("addRolePermission con rol o permiso inexistente responde error")
    void faltantes() {
        when(roleRepository.findById("x")).thenReturn(Optional.empty());
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(permission));

        assertNotFound("Rol o permiso no encontrado", () -> rolePermissionService.addRolePermission("x", "p-1"));
        verify(rolePermissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("removeRolePermission borra la relación o responde error")
    void remove() {
        RolePermission rp = new RolePermission(role, permission);
        when(rolePermissionRepository.findById("rp-1")).thenReturn(Optional.of(rp));
        when(rolePermissionRepository.findById("x")).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> rolePermissionService.removeRolePermission("rp-1"));
        verify(rolePermissionRepository).delete(rp);
        assertNotFound("Relación rol-permiso no encontrada", () -> rolePermissionService.removeRolePermission("x"));
    }
}
