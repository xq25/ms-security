package backend.ms_security.access.api.dto;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.user.api.dto.UserResponse;

/** Asignación de rol en una respuesta: el usuario sin contraseña (ADR-009). */
public record UserRoleResponse(String id, UserResponse user, Role role) {

    public static UserRoleResponse from(UserRole userRole) {
        return new UserRoleResponse(userRole.getId(), UserResponse.from(userRole.getUser()), userRole.getRole());
    }
}
