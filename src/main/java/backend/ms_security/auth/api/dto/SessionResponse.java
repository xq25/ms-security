package backend.ms_security.auth.api.dto;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.api.dto.UserResponse;

import java.util.Date;

/**
 * Sesión en una respuesta: el usuario sin contraseña (ADR-009).
 * Solo para el login, el registro, el 2FA y la sesión temporal: el cliente necesita su token, y code2FA lleva una marca de
 * estado ("ON VALIDATION", "NOT-FOUND"), nunca el código. GET /api/sessions usa SessionSummary (S-9).
 */
public record SessionResponse(String id, String token, Date expiration, String code2FA, boolean active,
        UserResponse user) {

    public static SessionResponse from(Session session) {
        return new SessionResponse(session.getId(), session.getToken(), session.getExpiration(),
                session.getCode2FA(), session.isActive(), UserResponse.from(session.getUser()));
    }
}
