package backend.ms_security.access.application;

import backend.ms_security.user.domain.User;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Collections;
import java.util.List;

/**
 * Resultado interno de evaluar un permiso (uso interno, no se expone por la API).
 * Además del resultado guarda el usuario del token y los nombres de sus roles,
 * para que el endpoint "authorize" (ADR-014) pueda informar quién hace la petición.
 */
@Getter
@AllArgsConstructor
public class AuthorizationDecision {

    private final ValidationResult result;
    private final User user;          // null si el token es inválido
    private final List<String> roleNames;

    public static AuthorizationDecision invalidToken() {
        return new AuthorizationDecision(ValidationResult.INVALID_TOKEN, null, Collections.emptyList());
    }
}
