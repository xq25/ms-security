package backend.ms_security.auth.application;

import backend.ms_security.auth.domain.Session;

/**
 * Resultado del login con Google, GitHub o Microsoft (ADR-027): entra con su sesión, le falta completar el registro de
 * paciente, o el proveedor no aceptó el token.
 */
public sealed interface OAuthLoginResult {

    /** El usuario existe y tiene su registro completo: sesión activa, sin 2FA. */
    record SignedIn(Session session) implements OAuthLoginResult {
    }

    /** El correo no está registrado, o es un usuario de OAuth sin rol: no se crea nada hasta que envíe sus datos de paciente. */
    record RegistrationRequired(String email, String name) implements OAuthLoginResult {
    }

    /** El proveedor no aceptó el token. */
    record Rejected() implements OAuthLoginResult {
    }
}
