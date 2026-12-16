package backend.ms_security.auth.api.dto;

/**
 * Respuesta 202 del login con Google, GitHub o Microsoft cuando falta completar el registro de paciente (ADR-027).
 * No trae sesión: el front pide los datos de paciente y los envía a register/oauth/{proveedor}.
 */
public record OAuthRegistrationRequired(boolean registrationRequired, String email, String name) {

    public OAuthRegistrationRequired(String email, String name) {
        this(true, email, name);
    }
}
