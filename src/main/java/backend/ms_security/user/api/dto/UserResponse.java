package backend.ms_security.user.api.dto;

import backend.ms_security.user.domain.User;

/** Usuario en una respuesta: nunca lleva la contraseña (ADR-009, P-2). */
public record UserResponse(String id, String name, String email) {

    /** null si no hay usuario (por ejemplo, un DBRef roto). */
    public static UserResponse from(User user) {
        return user == null ? null : new UserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
