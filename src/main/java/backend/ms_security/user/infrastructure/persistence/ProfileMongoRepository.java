package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.user.domain.Profile;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface ProfileMongoRepository extends MongoRepository<Profile, String> {

    @Query("{ 'user.$id' : ObjectId(?0) }")
    Profile findProfileByUserID(String userId);

    List<Profile> findByPhoto(String photo);
}
