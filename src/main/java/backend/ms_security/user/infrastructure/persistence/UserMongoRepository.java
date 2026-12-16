package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.user.domain.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Collection;
import java.util.List;

interface UserMongoRepository extends MongoRepository<User, String> {

    @Query("{'email': ?0}")
    User getUserByEmail(String email);

    long countByIdNotIn(Collection<String> ids);

    List<User> findByIdNotIn(Collection<String> ids, Pageable pageable);
}
