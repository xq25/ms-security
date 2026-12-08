package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.infrastructure.persistence.PermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.shared.api.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de PermissionService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class PermissionServiceTest {

    @Mock private PermissionRepository permissionRepository;
    @Mock private RolePermissionRepository rolePermissionRepository;
    @InjectMocks private PermissionService permissionService;

    /** El enum HttpMethods es de visibilidad de paquete (Models); se asigna por reflexión. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Permission permission(String id, String url, String method) {
        Permission permission = new Permission();
        permission.setId(id);
        permission.setUrl(url);
        permission.setModel("User");
        try {
            Class enumType = Permission.class.getDeclaredField("method").getType();
            ReflectionTestUtils.setField(permission, "method", Enum.valueOf(enumType, method));
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
        return permission;
    }

    @Test
    @DisplayName("consultas y no encontrado")
    void consultas() {
        Permission p = permission("p-1", "/api/users", "GET");
        when(permissionRepository.findAll()).thenReturn(List.of(p));
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(p));
        when(permissionRepository.findById("x")).thenReturn(Optional.empty());

        assertEquals("Permisos obtenidos correctamente", permissionService.find().getMessage());
        assertSame(p, permissionService.findById("p-1").getData());
        assertEquals("Permiso no encontrado", permissionService.findById("x").getMessage());
        assertEquals("Permiso no encontrado", permissionService.update("x", p).getMessage());
        assertEquals("Permiso no encontrado", permissionService.delete("x").getMessage());
    }

    @Test
    @DisplayName("create rechaza un permiso con la misma URL y método")
    void createDuplicado() {
        Permission p = permission(null, "/api/users", "GET");
        when(permissionRepository.getPermission("/api/users", "GET")).thenReturn(permission("p-1", "/api/users", "GET"));

        ApiResponse<Permission> response = permissionService.create(p);

        assertFalse(response.isSuccess());
        assertEquals("El permiso con esas características ya existe", response.getMessage());
        verify(permissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("create guarda la URL tal cual llega (con ? para los ids)")
    void create() {
        Permission p = permission(null, "/api/users/?", "PUT");
        when(permissionRepository.getPermission("/api/users/?", "PUT")).thenReturn(null);
        when(permissionRepository.save(p)).thenReturn(p);

        ApiResponse<Permission> response = permissionService.create(p);

        assertEquals("/api/users/?", response.getData().getUrl());
        assertEquals("Permiso creado correctamente", response.getMessage());
    }

    @Test
    @DisplayName("update no comprueba duplicados")
    void updateSinDuplicados() {
        Permission actual = permission("p-1", "/api/users", "GET");
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(actual));

        permissionService.update("p-1", permission(null, "/api/roles", "DELETE"));

        assertEquals("/api/roles", actual.getUrl());
        assertEquals("DELETE", actual.getMethodValue());
        verify(permissionRepository, never()).getPermission(any(), any());
        verify(permissionRepository).save(actual);
    }

    @Test
    @DisplayName("delete borra también las asignaciones a roles")
    void deleteEnCascada() {
        Permission actual = permission("p-1", "/api/users", "GET");
        List<RolePermission> roles = List.of(new RolePermission(new Role(), actual));
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(actual));
        when(rolePermissionRepository.getRolesByPermission("p-1")).thenReturn(roles);

        assertEquals("Permiso eliminado correctamente", permissionService.delete("p-1").getMessage());
        verify(rolePermissionRepository).deleteAll(roles);
        verify(permissionRepository).delete(actual);
    }
}
