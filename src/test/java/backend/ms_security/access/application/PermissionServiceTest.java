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
import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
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
        when(permissionRepository.findByMethod("GET")).thenReturn(List.of(permission("p-1", "/api/users", "GET")));

        assertConflict("El permiso con esas características ya existe", () -> permissionService.create(p));
        verify(permissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("ADR-013: create guarda la ruta como patrón; ? y {nombre} pasan a {id}")
    void create() {
        Permission p = permission(null, " /api/patients/document/CC?/x/{userId} ", "PUT");
        when(permissionRepository.findByMethod("PUT")).thenReturn(List.of());
        when(permissionRepository.save(p)).thenReturn(p);

        Permission response = permissionService.create(p);

        assertEquals("/api/patients/document/CC{id}/x/{id}", response.getUrl());
    }

    @Test
    @DisplayName("ADR-013: /api/users/{id} es el mismo permiso que /api/users/? ya guardado")
    void createDuplicadoFormatoViejo() {
        when(permissionRepository.findByMethod("GET")).thenReturn(List.of(permission("p-1", "/api/users/?", "GET")));

        assertConflict("El permiso con esas características ya existe",
                () -> permissionService.create(permission(null, "/api/users/{id}", "GET")));
        verify(permissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("ADR-013: una ruta mal escrita o sin método responde 400 y no se guarda")
    void createInvalido() {
        String invalid = "La ruta del permiso no es válida: debe empezar con /, sin tramos vacíos, y cada hueco ({id} o ?) al final de su tramo";
        for (String url : new String[] {"api/users", "/api//users", "/api/users/", "/api/{id}x", "/api/?x", "/api/a b", "/api/{1d}"}) {
            assertInvalidRequest(invalid, () -> permissionService.create(permission(null, url, "GET")));
        }
        assertInvalidRequest("La ruta del permiso es obligatoria", () -> permissionService.create(permission(null, " ", "GET")));
        assertInvalidRequest("El método del permiso es obligatorio", () -> permissionService.create(new Permission()));
        assertInvalidRequest("Faltan los datos del permiso", () -> permissionService.create(null));
        verify(permissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("update normaliza la ruta y no se cuenta a sí mismo como duplicado")
    void updateNormaliza() {
        Permission actual = permission("p-1", "/api/users/?", "GET");
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(actual));
        when(permissionRepository.findByMethod("GET")).thenReturn(List.of(actual));

        permissionService.update("p-1", permission(null, "/api/users/?", "GET"));

        assertEquals("/api/users/{id}", actual.getUrl());
        verify(permissionRepository).save(actual);
    }

    @Test
    @DisplayName("update a una ruta y método que ya tiene otro permiso responde 409")
    void updateDuplicado() {
        Permission actual = permission("p-1", "/api/users", "GET");
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(actual));
        when(permissionRepository.findByMethod("DELETE")).thenReturn(List.of(permission("p-2", "/api/roles/?", "DELETE")));

        assertConflict("El permiso con esas características ya existe",
                () -> permissionService.update("p-1", permission(null, "/api/roles/{id}", "DELETE")));
        assertEquals("/api/users", actual.getUrl());
        verify(permissionRepository, never()).save(any());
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
