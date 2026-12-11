package backend.ms_security.auth.application.port.out;

import backend.ms_security.user.domain.User;

/** Emite los tokens de sesión (ADR-007). */
public interface TokenIssuer {

    /** Token con la expiración por defecto. */
    String issue(User user);

    /** Token con una expiración propia en milisegundos (enlace de recuperar contraseña). */
    String issueTemporal(User user, long expirationMs);
}
