package backend.ms_security.access.application.port.out;

import backend.ms_security.auth.domain.Session;

import java.util.List;

/**
 * Quién hace la petición: el usuario del token, los nombres de sus roles (ADR-007, punto 3), y la sesión del token
 * con su alcance (null: sesión completa; ver Session.PASSWORD_RESET_SCOPE, S-5).
 */
public record Actor(String userId, List<String> roleNames, String sessionId, String scope) {

    public Actor {
        roleNames = roleNames == null ? List.of() : List.copyOf(roleNames);
    }

    public Actor(String userId, List<String> roleNames) {
        this(userId, roleNames, null, null);
    }

    /** true si la petición viene de una sesión de recuperar contraseña (ADR-014, S-5). */
    public boolean isPasswordReset() {
        return Session.PASSWORD_RESET_SCOPE.equals(this.scope);
    }
}
