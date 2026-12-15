package backend.ms_security.access.application;

import backend.ms_security.user.domain.User;
import lombok.Getter;

import java.util.Collections;
import java.util.List;

/**
 * Resultado interno de evaluar un permiso (uso interno, no se expone por la API).
 * Además del resultado guarda el usuario del token y los nombres de sus roles,
 * para que el endpoint "authorize" (ADR-014) pueda informar quién hace la petición,
 * y la sesión del token con su alcance (S-5).
 */
@Getter
public class AuthorizationDecision {

    private final ValidationResult result;
    private final User user;          // null si el token es inválido
    private final List<String> roleNames;
    private final String sessionId;   // null si el token es inválido
    private final String scope;       // null: sesión completa

    public AuthorizationDecision(ValidationResult result, User user, List<String> roleNames) {
        this(result, user, roleNames, null, null);
    }

    public AuthorizationDecision(ValidationResult result, User user, List<String> roleNames, String sessionId,
            String scope) {
        this.result = result;
        this.user = user;
        this.roleNames = roleNames;
        this.sessionId = sessionId;
        this.scope = scope;
    }

    public static AuthorizationDecision invalidToken() {
        return new AuthorizationDecision(ValidationResult.INVALID_TOKEN, null, Collections.emptyList());
    }
}
