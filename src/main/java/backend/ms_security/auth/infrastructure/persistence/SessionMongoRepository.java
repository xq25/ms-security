package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface SessionMongoRepository extends MongoRepository<Session, String> {

    boolean existsByResetTokenId(String resetTokenId);

    @Query("{ 'user.$id' : ObjectId(?0) }")
    List<Session> findByUserId(String userId);
}
