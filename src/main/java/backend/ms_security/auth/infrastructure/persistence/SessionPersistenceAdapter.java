package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Component
class SessionPersistenceAdapter implements SessionRepository {

    private final SessionMongoRepository repository;
    private final ReferenceBatchReader reader;
    private final MongoOperations mongo;

    SessionPersistenceAdapter(SessionMongoRepository repository, ReferenceBatchReader reader, MongoOperations mongo) {
        this.repository = repository;
        this.reader = reader;
        this.mongo = mongo;
    }

    /** Abierta: activa (2FA validado, sin logout), sin vencer y que no es de recuperar contraseña (ADR-014). */
    static Query openAt(Date now) {
        return new Query(Criteria.where("active").is(true)
                .and("expiration").gt(now)
                .and("scope").ne(Session.PASSWORD_RESET_SCOPE));
    }

    @Override
    public long countOpenAt(Date now) {
        return this.mongo.count(openAt(now), Session.class);
    }

    @Override
    public long countUsersWithOpenSessionAt(Date now) {
        return this.mongo.findDistinct(openAt(now), "user.$id", this.mongo.getCollectionName(Session.class), ObjectId.class).size();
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
