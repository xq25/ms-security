package backend.ms_security.auth.application.port.out;

/** Hash de contraseñas (ADR-007; el algoritmo lo decide ADR-012). */
public interface PasswordHasher {

    String hash(String rawPassword);

    /** true si la contraseña en claro corresponde al hash guardado; false si alguno es null. */
    boolean matches(String rawPassword, String hashedPassword);

    /**
     * true si el hash guardado usa un formato o parámetros viejos (ADR-012): quien tenga la contraseña en claro
     * (el login) debe guardar {@link #hash} de nuevo.
     */
    boolean needsRehash(String hashedPassword);
}
