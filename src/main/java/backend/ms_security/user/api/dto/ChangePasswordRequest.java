package backend.ms_security.user.api.dto;

/** Cuerpo de PUT /api/users/{id}/password (ADR-009). */
public record ChangePasswordRequest(String password) {
}
