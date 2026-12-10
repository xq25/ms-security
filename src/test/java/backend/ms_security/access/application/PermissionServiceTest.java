package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static backend.ms_security.support.DomainAssertions.assertConflict;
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

        assertDoesNotThrow(() -> permissionService.find());
        assertSame(p, permissionService.findById("p-1"));
        assertNotFound("Permiso no encontrado", () -> permissionService.findById("x"));
        assertNotFound("Permiso no encontrado", () -> permissionService.update("x", p));
        assertNotFound("Permiso no encontrado", () -> permissionService.delete("x"));
    }

    @Test
    @DisplayName("create rechaza un permiso con la misma URL y método")
    void createDuplicado() {
        Permission p = permission(null, "/api/users", "GET");
        when(permissionRepository.findByUrlAndMethod("/api/users", "GET")).thenReturn(Optional.ofNullable(permission("p-1", "/api/users", "GET")));

        assertConflict("El permiso con esas características ya existe", () -> permissionService.create(p));
        verify(permissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("create guarda la URL tal cual llega (con ? para los ids)")
    void create() {
        Permission p = permission(null, "/api/users/?", "PUT");
        when(permissionRepository.findByUrlAndMethod("/api/users/?", "PUT")).thenReturn(Optional.ofNullable(null));
        when(permissionRepository.save(p)).thenReturn(p);

        Permission response = permissionService.create(p);

        assertEquals("/api/users/?", response.getUrl());
    }

    @Test
    @DisplayName("update no comprueba duplicados")
    void updateSinDuplicados() {
        Permission actual = permission("p-1", "/api/users", "GET");
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(actual));

        permissionService.update("p-1", permission(null, "/api/roles", "DELETE"));

        assertEquals("/api/roles", actual.getUrl());
        assertEquals("DELETE", actual.getMethodValue());
        verify(permissionRepository, never()).findByUrlAndMethod(any(), any());
        verify(permissionRepository).save(actual);
    }

    @Test
    @DisplayName("delete borra también las asignaciones a roles")
    void deleteEnCascada() {
        Permission actual = permission("p-1", "/api/users", "GET");
        List<RolePermission> roles = List.of(new RolePermission(new Role(), actual));
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(actual));
        when(rolePermissionRepository.findByPermissionId("p-1")).thenReturn(roles);

        assertDoesNotThrow(() -> permissionService.delete("p-1"));
        verify(rolePermissionRepository).deleteAll(roles);
        verify(permissionRepository).delete(actual);
    }
}
