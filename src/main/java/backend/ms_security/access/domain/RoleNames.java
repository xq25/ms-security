package backend.ms_security.access.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Nombres de rol (ADR-010 §2 y §4): minúsculas, sin tildes ni espacios, palabras separadas con guion.
 * Los roles del sistema no se renombran ni se borran desde la API, y el servicio no arranca sin ellos.
 * {@code admin} se escribe así porque ms-clasificator lo compara exacto.
 */
public final class RoleNames {

    public static final String PATIENT = "patient";
    public static final String DOCTOR = "doctor";
    public static final String ADMIN = "admin";
    public static final String SECURITY_ADMIN = "security-admin";
    public static final String CATALOG_ADMIN = "catalog-admin";

    public static final List<String> SYSTEM = List.of(PATIENT, DOCTOR, ADMIN, SECURITY_ADMIN, CATALOG_ADMIN);

    private static final Pattern VALID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    private RoleNames() {
    }

    public static boolean isSystem(String name) {
        return SYSTEM.contains(name);
    }

    /** El nombre recortado y en minúsculas, o vacío si no cumple la regla. No convierte espacios ni tildes. */
    public static Optional<String> normalize(String name) {
        if (name == null) return Optional.empty();
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return VALID.matcher(normalized).matches() ? Optional.of(normalized) : Optional.empty();
    }
}
