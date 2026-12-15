package backend.ms_security.access.application;

import backend.ms_security.support.TestCurrentActor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** Regla de pertenencia: dueño o administrador (ADR-008). */
class OwnershipPolicyTest {

    private final TestCurrentActor actor = TestCurrentActor.admin();
    private final OwnershipPolicy policy = actor.policy();

    @Test
    @DisplayName("el dueño pasa; otro usuario no")
    void dueno() {
        actor.as("u-1", "patient", "doctor");

        assertTrue(policy.allows("u-1"));
        assertFalse(policy.allows("u-2"));
        assertFalse(policy.allows(null));
        assertFalse(policy.isAdmin());
        assertEquals("u-1", policy.actorId().orElseThrow());
    }

    @ParameterizedTest(name = "\"{0}\" es administrador")
    @ValueSource(strings = {"admin", "security-admin"})
    @DisplayName("admin y security-admin son administradores")
    void administradores(String role) {
        actor.as("u-1", "patient", role);

        assertTrue(policy.isAdmin());
        assertTrue(policy.allows("u-2"));
        assertTrue(policy.allows(null));
    }

    @ParameterizedTest(name = "\"{0}\" no es administrador")
    @ValueSource(strings = {"doctor", "patient", "administrador", "catalog-admin", "Admin", "Security Admin", " admin "})
    @DisplayName("ningún otro rol es administrador: tampoco el de catálogos (ADR-008) ni otra escritura del nombre (ADR-010)")
    void noAdministradores(String role) {
        actor.as("u-1", role);

        assertFalse(policy.isAdmin());
        assertFalse(policy.allows("u-2"));
    }

    @Test
    @DisplayName("sin usuario en la petición no pasa nadie")
    void sinActor() {
        actor.none();

        assertFalse(policy.allows("u-1"));
        assertFalse(policy.isAdmin());
        assertTrue(policy.actorId().isEmpty());
    }
}
