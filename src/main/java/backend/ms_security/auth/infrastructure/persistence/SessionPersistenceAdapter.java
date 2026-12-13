package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class SessionPersistenceAdapter implements SessionRepository {

    private final SessionMongoRepository repository;
    private final ReferenceBatchReader reader;

    SessionPersistenceAdapter(SessionMongoRepository repository, ReferenceBatchReader reader) {
        this.repository = repository;
        this.reader = reader;
    }

    @Override
    public List<Session> findAll() {
        return reader.find(new Query(), Session.class); // R-1: en bloque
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
        return reader.find(new Query(Criteria.where("user.$id").is(new ObjectId(userId))), Session.class); // R-1: en bloque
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
