package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.DisplayName;
import static org.mockito.ArgumentMatchers.any;
import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static backend.ms_security.support.DomainAssertions.assertConflict;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertNotFound;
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

        assertEquals(List.of(admin), roleService.find());
        assertSame(admin, roleService.findById("r-admin"));
        assertNotFound("Rol no encontrado", () -> roleService.findById("x"));
        assertNotFound("Rol no encontrado", () -> roleService.update("x", new Role()));
        assertNotFound("Rol no encontrado", () -> roleService.delete("x"));
    }

    @Test
    @DisplayName("ADR-010 §2: create guarda el nombre recortado y en minúsculas")
    void createNormaliza() {
        when(roleRepository.findByName("auditor")).thenReturn(Optional.empty());
        when(roleRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        assertEquals("auditor", roleService.create(new Role(null, " Auditor ", "Revisa")).getName());
    }

    @ParameterizedTest
    @DisplayName("ADR-010 §2: un nombre con espacios, tildes u otros signos responde 400; no se convierte a escondidas")
    @ValueSource(strings = {"Médico Jefe", "security admin", "catalog_admin", "-admin", "admin-", "a--b", "rol/x"})
    void createNombreInvalido(String name) {
        assertInvalidRequest(INVALID, () -> roleService.create(new Role(null, name, "")));
        verify(roleRepository, never()).save(any());
    }

    @Test
    @DisplayName("sin nombre: 400")
    void createSinNombre() {
        when(roleRepository.findById("r-admin")).thenReturn(Optional.of(new Role("r-admin", "admin", "")));

        assertInvalidRequest("El nombre del rol es obligatorio", () -> roleService.create(new Role(null, "  ", "")));
        assertInvalidRequest("El nombre del rol es obligatorio", () -> roleService.update("r-admin", new Role()));
        verify(roleRepository, never()).save(any());
    }

    @Test
    @DisplayName("S-15 corregido: otro \"Admin\" responde 409")
    void createRepetido() {
        when(roleRepository.findByName("admin")).thenReturn(Optional.of(new Role("r-admin", "admin", "")));

        assertConflict("Ya existe un rol con ese nombre", () -> roleService.create(new Role(null, "Admin", "Duplicado")));
        verify(roleRepository, never()).save(any());
    }

    @Test
    @DisplayName("S-15 corregido: renombrar un rol del sistema (doctor → admin) responde 409")
    void renombrarRolDelSistema() {
        Role doctor = new Role("r-doctor", "doctor", "Médico");
        when(roleRepository.findById("r-doctor")).thenReturn(Optional.of(doctor));

        assertConflict("Los roles del sistema no se pueden renombrar ni borrar",
                () -> roleService.update("r-doctor", new Role(null, "admin", "Escalada")));
        assertEquals("doctor", doctor.getName());
        verify(roleRepository, never()).save(any());
    }

    @Test
    @DisplayName("la descripción de un rol del sistema sí se edita")
    void descripcionDeRolDelSistema() {
        Role doctor = new Role("r-doctor", "doctor", "Médico");
        when(roleRepository.findById("r-doctor")).thenReturn(Optional.of(doctor));
        when(roleRepository.findByName("doctor")).thenReturn(Optional.of(doctor));

        Role response = roleService.update("r-doctor", new Role(null, " Doctor ", "Médico tratante"));

        assertEquals("doctor", response.getName());
        assertEquals("Médico tratante", response.getDescription());
        verify(roleRepository).save(doctor);
    }

    @Test
    @DisplayName("un rol propio se renombra, pero no al nombre de otro rol (409)")
    void renombrarRolPropio() {
        Role auditor = new Role("r-aud", "auditor", "");
        when(roleRepository.findById("r-aud")).thenReturn(Optional.of(auditor));
        when(roleRepository.findByName("revisor")).thenReturn(Optional.empty());
        when(roleRepository.findByName("admin")).thenReturn(Optional.of(new Role("r-admin", "admin", "")));

        assertEquals("revisor", roleService.update("r-aud", new Role(null, "Revisor", "")).getName());
        assertConflict("Ya existe un rol con ese nombre", () -> roleService.update("r-aud", new Role(null, "admin", "")));
    }

    @ParameterizedTest
    @DisplayName("S-15 corregido: borrar un rol del sistema responde 409 y no toca sus asignaciones")
    @ValueSource(strings = {"patient", "doctor", "admin", "security-admin", "catalog-admin"})
    void borrarRolDelSistema(String name) {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(new Role("r-1", name, "")));

        assertConflict("Los roles del sistema no se pueden renombrar ni borrar", () -> roleService.delete("r-1"));
        verifyNoInteractions(userRoleRepository, rolePermissionRepository);
        verify(roleRepository, never()).delete(any());
    }

    @Test
    @DisplayName("borrar un rol propio quita también sus asignaciones y permisos")
    void deleteEnCascada() {
        Role auditor = new Role("r-aud", "auditor", "");
        List<UserRole> users = List.of(new UserRole(new User(), auditor));
        List<RolePermission> permissions = List.of(new RolePermission(auditor, new Permission()));
        when(roleRepository.findById("r-aud")).thenReturn(Optional.of(auditor));
        when(userRoleRepository.findByRoleId("r-aud")).thenReturn(users);
        when(rolePermissionRepository.findByRoleId("r-aud")).thenReturn(permissions);

        assertDoesNotThrow(() -> roleService.delete("r-aud"));
        verify(userRoleRepository).deleteAll(users);
        verify(rolePermissionRepository).deleteAll(permissions);
        verify(roleRepository).delete(auditor);
    }

    private static final String INVALID =
            "El nombre del rol no es válido: minúsculas sin tildes ni espacios, con guiones entre palabras (por ejemplo, catalog-admin)";
}
