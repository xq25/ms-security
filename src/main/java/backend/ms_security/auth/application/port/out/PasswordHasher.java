package backend.ms_security.auth.application.port.out;

/** Hash de contraseñas (ADR-007; el algoritmo lo decide ADR-012). */
public interface PasswordHasher {

    String hash(String rawPassword);

    /** true si la contraseña en claro corresponde al hash guardado. */
    boolean matches(String rawPassword, String hashedPassword);
}
