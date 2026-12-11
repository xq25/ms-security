package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Activa la sesión pendiente del login si el código 2FA coincide. */
@Service
public class VerifySecondFactor {

    private final SessionRepository sessionRepository;
    private final SessionService sessionService;

    public VerifySecondFactor(SessionRepository sessionRepository, SessionService sessionService) {
        this.sessionRepository = sessionRepository;
        this.sessionService = sessionService;
    }

    /**
     * Vacío si la sesión no existe o el código no coincide.
     * BUG CONOCIDO S-4: no comprueba el vencimiento ni limita los intentos.
     */
    public Optional<Session> verify(String code2FA, String sessionId) {
        Session session = this.sessionRepository.findById(sessionId).orElse(null);

        if (session != null && session.getCode2FA() != null && session.getCode2FA().equals(code2FA)) {
            session.setActive(true);
            return Optional.of(this.sessionService.update(sessionId, session));
        }
        return Optional.empty();
    }
}
