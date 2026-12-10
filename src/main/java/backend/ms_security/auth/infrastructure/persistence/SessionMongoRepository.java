package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

interface SessionMongoRepository extends MongoRepository<Session, String> {

    @Query("{ 'token': ?0, 'active': false }")
    Session findInvalidatedSessionByToken(String token);
}
