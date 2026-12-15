package backend.ms_security.access.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** ADR-013, opción B: un hueco solo acepta un id completo (ObjectId o número). */
class RoutePatternTest {

    @ParameterizedTest(name = "{0} con {1} → {2}")
    @DisplayName("coincidencia tramo por tramo")
    @CsvSource({
            "/api/patients/{id},                         /api/patients/6a0b6a301041bc61dc39cbf5,  true",
            "/api/patients/{id},                         /api/patients/12,                        true",
            "/api/patients/{id},                         /api/patients/count,                     false",
            "/api/patients/{id},                         /api/patients/6a0b6a301041bc61dc39cbf,   false",
            "/api/patients/{id},                         /api/patients/12a,                       false",
            "/api/patients/{id},                         /api/patients,                           false",
            "/api/patients/{id},                         /api/patients/12/x,                      false",
            "/api/patients/{id},                         /api/patients/12/,                       false",
            "/api/patients/count,                        /api/patients/count,                     true",
            "/api/users/{id}/session/{id},               /api/users/6a0b6a301041bc61dc39cbf5/session/7, true",
            "/api/users/?,                               /api/users/6a0b6a301041bc61dc39cbf5,     false",
            "/api/users/{id},                            /api/users/?,                            false",
            "/api/patients/document/CC?,                 /api/patients/document/CC10203040,       false",
            "/api/patients/document/CC{id},              /api/patients/document/CC10203040,       true",
            "/api/patients/document/CC{id},              /api/patients/document/TI10203040,       false",
            "/api/patients/document/CC{id},              /api/patients/document/CC,               false",
            "/api/patients/document/CC{id},              /api/patients/document/CCabc,            false",
            "/api/medical-images/undianosed/doctor/me/image-type/{id}, /api/medical-images/undianosed/doctor/me/image-type/5, true",
            "/api/medical-images/undianosed/doctor/{id}/image-type/{id}, /api/medical-images/undianosed/doctor/me/image-type/5, false",
            "/api/users/email/{id},                      /api/users/email/ana23@x.com,            false",
            "/api/v2/users,                              /api/v2/users,                           true",
            "/api/v2/users,                              /api/v3/users,                           false",
            "/api/users,                                 /api/Users,                              false",
    })
    void matches(String pattern, String path, boolean expected) {
        assertEquals(expected, RoutePattern.matches(pattern, path));
    }

    @ParameterizedTest
    @DisplayName("sin patrón, sin ruta o sin / inicial no coincide")
    @ValueSource(strings = {"", "api/users"})
    void sinBarraInicial(String path) {
        assertFalse(RoutePattern.matches("/api/users", path));
        assertFalse(RoutePattern.matches(path, "/api/users"));
        assertFalse(RoutePattern.matches(null, "/api/users"));
        assertFalse(RoutePattern.matches("/api/users", null));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("normalize: un patrón válido se guarda recortado y sin cambios")
    @CsvSource({
            "/api/users/{id},                  /api/users/{id}",
            "/api/users/{id}/session/{id},     /api/users/{id}/session/{id}",
            "/api/patients/document/CC{id},    /api/patients/document/CC{id}",
            "' /api/roles ',                   /api/roles",
            "/,                                /",
    })
    void normalize(String pattern, String expected) {
        assertEquals(Optional.of(expected), RoutePattern.normalize(pattern));
    }

    @ParameterizedTest
    @DisplayName("normalize: patrones mal escritos; ? (formato viejo) y huecos con otro nombre tampoco valen")
    @ValueSource(strings = {"api/users", "/api//users", "/api/users/", "/api/{id}x", "/api/?", "/api/users/?", "/api/CC?",
            "/api/{userId}", "/api/{id}{id}", "/api/a b", "/api/{1d}", "/api/{}", "/api/{id", "/api/x?y"})
    void invalido(String pattern) {
        assertTrue(RoutePattern.normalize(pattern).isEmpty());
    }
}
