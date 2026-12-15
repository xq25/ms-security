package backend.ms_security.auth.api.dto;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.api.dto.UserResponse;

import java.util.Date;

/**
 * Sesión en GET /api/sessions (ADR-015, S-9): sin token ni código 2FA, que bastarían para usar la sesión ajena.
 * El usuario va sin contraseña (ADR-009).
 */
public record SessionSummary(String id, Date expiration, boolean active, String scope, UserResponse user) {

    public static SessionSummary from(Session session) {
        return new SessionSummary(session.getId(), session.getExpiration(), session.isActive(), session.getScope(),
                UserResponse.from(session.getUser()));
    }
}
