package backend.ms_security.auth.api.dto;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.api.dto.UserResponse;

import java.util.Date;

/**
 * Sesión en una respuesta: el usuario sin contraseña (ADR-009).
 * BUG CONOCIDO S-9: GET /api/sessions sigue mostrando token y código 2FA; se corrige en la fase 7 (ADR-015).
 */
public record SessionResponse(String id, String token, Date expiration, String code2FA, boolean active,
        UserResponse user) {

    public static SessionResponse from(Session session) {
        return new SessionResponse(session.getId(), session.getToken(), session.getExpiration(),
                session.getCode2FA(), session.isActive(), UserResponse.from(session.getUser()));
    }
}
