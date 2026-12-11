package backend.ms_security.auth.application.port.out;

import backend.ms_security.user.domain.User;

import java.util.Date;
import java.util.Optional;

/** Lee y valida los tokens de sesión (ADR-007). */
public interface TokenVerifier {

    /** true si la firma es válida y el token no expiró. */
    boolean isValid(String token);

    /** Usuario del token (id, nombre y correo); vacío si el token es inválido o expiró. */
    Optional<User> userFrom(String token);

    /** Id de la sesión del token (sid); vacío si el token es inválido, expiró o no lleva sesión (ADR-014, S-3). */
    Optional<String> sessionIdFrom(String token);

    /** Id de un solo uso del enlace de recuperar contraseña; vacío si no es un token de ese alcance o no es válido. */
    Optional<String> passwordResetIdFrom(String token);

    /** Expiración del token; vacía si el token es inválido o expiró. */
    Optional<Date> expirationOf(String token);
}
