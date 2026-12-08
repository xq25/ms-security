package backend.ms_security.auth.application;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.persistence.SessionRepository;
import backend.ms_security.shared.domain.exception.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SessionService {

    private final SessionRepository theSessionRepository;

    public SessionService(SessionRepository theSessionRepository) {
        this.theSessionRepository = theSessionRepository;
    }

    public List<Session> find() {
        return this.theSessionRepository.findAll();
    }

    public Session findById(String id) {
        Session session = this.theSessionRepository.findById(id).orElse(null);
        if (session == null) throw new NotFoundException("Sesión no encontrada");
        return session;
    }

    public Session create(Session newSession) {
        return this.theSessionRepository.save(newSession);
    }

    public Session update(String id, Session newSession) {
        Session actual = this.theSessionRepository.findById(id).orElse(null);
        if (actual == null) throw new NotFoundException("Sesión no encontrada");
        actual.setToken(newSession.getToken());
        actual.setExpiration(newSession.getExpiration());
        actual.setCode2FA(newSession.getCode2FA());
        actual.setUser(newSession.getUser());
        actual.setActive(newSession.isActive());
        this.theSessionRepository.save(actual);
        return actual;
    }

    public void delete(String id) {
        Session session = this.theSessionRepository.findById(id).orElse(null);
        if (session == null) throw new NotFoundException("Sesión no encontrada");
        this.theSessionRepository.delete(session);
    }

    public boolean invalidateSession(String id) {
        Session theSession = this.theSessionRepository.findById(id).orElse(null);
        if (theSession == null) return false;
        theSession.setActive(false);
        this.theSessionRepository.save(theSession);
        return true;
    }

    public boolean isTokenAlreadyUsed(String token) {
        return this.theSessionRepository.findInvalidatedSessionByToken(token) != null;
    }
}