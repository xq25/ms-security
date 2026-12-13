package backend.ms_security.access.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class RoleNamesTest {

    @ParameterizedTest
    @DisplayName("normalize: recorta y pasa a minúsculas")
    @CsvSource({"' Auditor ', auditor", "Security-Admin, security-admin", "nivel2, nivel2"})
    void normaliza(String name, String expected) {
        assertEquals(expected, RoleNames.normalize(name).orElseThrow());
    }

    @ParameterizedTest
    @DisplayName("normalize: no convierte espacios, tildes ni otros signos")
    @ValueSource(strings = {"", "Security Admin", "médico", "catalog_admin", "-a", "a-", "a--b", "a.b"})
    void invalidos(String name) {
        assertTrue(RoleNames.normalize(name).isEmpty());
    }

    @ParameterizedTest
    @DisplayName("roles del sistema: los cinco, escritos exacto")
    @CsvSource({"patient, true", "doctor, true", "admin, true", "security-admin, true", "catalog-admin, true", "Admin, false", "auditor, false"})
    void sistema(String name, boolean system) {
        assertEquals(system, RoleNames.isSystem(name));
    }
}
