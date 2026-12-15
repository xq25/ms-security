package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.domain.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** ADR-010 §4 y §5: roles por defecto por nombre y comprobación de los roles del sistema al arrancar. */
class DefaultRolesTest {

    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final DefaultRoles defaultRoles = new DefaultRoles(roleRepository, " patient ", "doctor");

    private static List<Role> roles(String... names) {
        return Stream.of(names).map(n -> new Role("r-" + n, n, "")).toList();
    }

    @Test
    @DisplayName("find: la clave, sin distinguir mayúsculas, se resuelve por el nombre configurado; otra clave no")
    void find() {
        Role patient = new Role("r-p", "patient", "");
        when(roleRepository.findByName("patient")).thenReturn(Optional.of(patient));

        assertSame(patient, defaultRoles.find(" PATIENT ").orElseThrow());
        assertTrue(defaultRoles.find("admin").isEmpty());
        assertTrue(defaultRoles.find(null).isEmpty());
        verify(roleRepository, never()).findByName("admin");
    }

    @Test
    @DisplayName("arranca si están los cinco roles del sistema (y otros propios)")
    void arranca() {
        when(roleRepository.findAll()).thenReturn(roles("patient", "doctor", "admin", "security-admin", "catalog-admin", "auditor"));

        assertDoesNotThrow(() -> defaultRoles.run(null));
    }

    @Test
    @DisplayName("no arranca si falta un rol del sistema, y dice cuál y qué correr")
    void noArranca() {
        when(roleRepository.findAll()).thenReturn(roles("Patient", "doctor", "admin", "security-admin"));

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> defaultRoles.run(null));
        assertEquals("Faltan roles del sistema: patient, catalog-admin. Corra docker/init/mongo-init.js sobre la base (docker/init/README.md)",
                e.getMessage());
    }

    @Test
    @DisplayName("un default.role con un nombre que no existe (por ejemplo, el ObjectId viejo) también impide arrancar")
    void configuracionVieja() {
        DefaultRoles old = new DefaultRoles(roleRepository, "6a0b6a301041bc61dc39cbf5", "doctor");
        when(roleRepository.findAll()).thenReturn(roles("patient", "doctor", "admin", "security-admin", "catalog-admin"));

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> old.run(null));
        assertTrue(e.getMessage().startsWith("Faltan roles del sistema: 6a0b6a301041bc61dc39cbf5."), e.getMessage());
    }
}
