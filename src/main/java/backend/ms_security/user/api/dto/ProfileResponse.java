package backend.ms_security.user.api.dto;

import backend.ms_security.user.domain.Profile;

/**
 * Perfil en una respuesta. El usuario va anidado con id, nombre y correo, sin contraseña: el front lee
 * profile.user.id, .name y .email (ADR-009).
 */
public record ProfileResponse(String id, String phone, String photo, UserResponse user) {

    public static ProfileResponse from(Profile profile) {
        return new ProfileResponse(profile.getId(), profile.getPhone(), profile.getPhoto(),
                UserResponse.from(profile.getUser()));
    }
}
