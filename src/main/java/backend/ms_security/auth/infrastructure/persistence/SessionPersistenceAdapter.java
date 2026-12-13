package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class SessionPersistenceAdapter implements SessionRepository {

    private final SessionMongoRepository repository;

    SessionPersistenceAdapter(SessionMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Session> findAll() {
        return repository.findAll();
    }

    @Override
    public Optional<Session> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public boolean existsByResetTokenId(String resetTokenId) {
        return repository.existsByResetTokenId(resetTokenId);
    }

    @Override
    public List<Session> findByUserId(String userId) {
        return repository.findByUserId(userId);
    }

    @Override
    public Session save(Session session) {
        return repository.save(session);
    }

    @Override
    public void delete(Session session) {
        repository.delete(session);
    }

    @Override
    public void deleteAll(List<Session> sessions) {
        repository.deleteAll(sessions);
    }
}
