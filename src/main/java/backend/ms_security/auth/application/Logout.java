package backend.ms_security.auth.application;

import org.springframework.stereotype.Service;

/** Cierra la sesión (la marca inactiva): su token deja de servir aunque no haya vencido (ADR-014, S-3). */
@Service
public class Logout {

    private final SessionService sessionService;

    public Logout(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    /** false si la sesión no existe. */
    public boolean logout(String sessionId) {
        return this.sessionService.invalidateSession(sessionId);
    }
}
