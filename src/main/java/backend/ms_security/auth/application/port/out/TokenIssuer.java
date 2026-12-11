package backend.ms_security.auth.application.port.out;

import backend.ms_security.user.domain.User;

/** Emite los tokens de sesión (ADR-007). */
public interface TokenIssuer {

    /** Token de sesión con la expiración por defecto; lleva el id de la sesión (sid) para poder revocarlo (S-3). */
    String issue(User user, String sessionId);

    /** Token con una expiración propia en milisegundos (enlace de recuperar contraseña). */
    String issueTemporal(User user, long expirationMs);
}
