package backend.ms_security.auth.application.port.out;

import backend.ms_security.auth.domain.PasswordReset;

/** Enlace de recuperar contraseña vigente por usuario (ADR-025, ADR-006). */
public interface PasswordResetRepository {

    /** Guarda el enlace nuevo del usuario; el anterior deja de servir. */
    void replace(PasswordReset reset);

    /**
     * Usa el enlace: lo borra solo si es el vigente del usuario y no venció, en una sola operación atómica (dos
     * aperturas a la vez no pueden usarlo las dos).
     *
     * @return true si era el vigente
     */
    boolean consume(String userId, String resetId);

    /** Anula el enlace pendiente del usuario, si lo hay (cambio de contraseña, borrado del usuario). */
    void discard(String userId);
}
