package backend.ms_security.auth.application.port.out;

import backend.ms_security.user.domain.User;

/** Emite los tokens de sesión (ADR-007). */
public interface TokenIssuer {

    /** Token de sesión con la expiración por defecto; lleva el id de la sesión (sid) para poder revocarlo (S-3). */
    String issue(User user, String sessionId);

    /** Token de sesión con una expiración propia en milisegundos (sesión de recuperar contraseña, S-5). */
    String issue(User user, String sessionId, long expirationMs);

    /**
     * Token del enlace de recuperar contraseña (ADR-014, S-5): alcance password-reset y un id de un solo uso (jti).
     * No lleva sesión, así que no sirve como token de acceso.
     */
    String issuePasswordResetLink(User user, String resetId, long expirationMs);
}
