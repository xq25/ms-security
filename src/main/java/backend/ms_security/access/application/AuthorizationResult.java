package backend.ms_security.access.application;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Cuerpo "data" de POST /api/public/security/authorize (ADR-014, fase 1).
 * allowed: si el rol del usuario puede usar MÉTODO + URL (misma regla que permissions-validation).
 * userId:  id del usuario del token, o null si el token es inválido.
 * roles:   nombres de los roles del usuario (p. ej. "admin", "doctor", "patient"; ADR-010).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthorizationResult {
    private boolean allowed;
    private String userId;
    private List<String> roles;
}
