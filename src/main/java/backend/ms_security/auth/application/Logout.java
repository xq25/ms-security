package backend.ms_security.auth.application;

import backend.ms_security.shared.domain.exception.InvalidRequestException;
import org.springframework.stereotype.Service;

/** Cierra la sesión (la marca inactiva): su token deja de servir aunque no haya vencido (ADR-014, S-3). */
@Service
public class Logout {

    private final SessionService sessionService;

    public Logout(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    /**
     * false si la sesión no existe.
     *
     * @throws InvalidRequestException (400) si no llega el id: antes respondía 500 (B-7)
     */
    public boolean logout(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new InvalidRequestException("El id de la sesión es obligatorio");
        }
        return this.sessionService.invalidateSession(sessionId);
    }
}
