package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.application.port.out.PasswordResetRepository;
import backend.ms_security.auth.domain.PasswordReset;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.Date;

@Component
class PasswordResetPersistenceAdapter implements PasswordResetRepository {

    private final MongoOperations mongo;

    PasswordResetPersistenceAdapter(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void replace(PasswordReset reset) {
        mongo.save(reset); // mismo _id (el usuario): reemplaza el documento anterior
    }

    @Override
    public boolean consume(String userId, String resetId) {
        Query vigente = Query.query(Criteria.where("_id").is(userId)
                .and("resetId").is(resetId)
                .and("expiration").gt(new Date()));
        return mongo.findAndRemove(vigente, PasswordReset.class) != null;
    }

    @Override
    public void discard(String userId) {
        mongo.remove(Query.query(Criteria.where("_id").is(userId)), PasswordReset.class);
    }
}
