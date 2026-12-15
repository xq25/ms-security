package backend.ms_security.auth.application;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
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


    public void delete(String id) {
        Session session = this.theSessionRepository.findById(id).orElse(null);
        if (session == null) throw new NotFoundException("Sesión no encontrada");
        this.theSessionRepository.delete(session);
    }

}