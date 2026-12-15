package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import org.springframework.data.mongodb.repository.MongoRepository;


interface SessionMongoRepository extends MongoRepository<Session, String> {

    boolean existsByResetTokenId(String resetTokenId);

}
