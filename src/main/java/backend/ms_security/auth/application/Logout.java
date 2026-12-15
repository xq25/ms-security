package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import org.springframework.stereotype.Service;

/**
 * Cierra la sesión del token que llega (ADR-014, S-3; ADR-015, S-16): la marca inactiva y su token deja de servir
 * aunque no haya vencido. Solo cierra la sesión propia: el id que venga en el cuerpo no se usa.
 */
@Service
public class Logout {

    private final TokenVerifier tokenVerifier;
    private final SessionRepository sessionRepository;

    public Logout(TokenVerifier tokenVerifier, SessionRepository sessionRepository) {
        this.tokenVerifier = tokenVerifier;
        this.sessionRepository = sessionRepository;
    }

    /** true si cerró la sesión; false si el token es inválido, venció o su sesión ya estaba cerrada. */
    public boolean logout(String token) {
        if (token == null || token.isBlank()) return false;
        Session session = this.tokenVerifier.sessionIdFrom(token).flatMap(this.sessionRepository::findById).orElse(null);
        if (session == null || !session.isActive() || !token.equals(session.getToken())) return false;
        session.setActive(false);
        this.sessionRepository.save(session);
        return true;
    }
}
