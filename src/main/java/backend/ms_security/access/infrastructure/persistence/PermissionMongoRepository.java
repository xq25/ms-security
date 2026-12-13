package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Permission;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface PermissionMongoRepository extends MongoRepository<Permission, String> {

    @Query("{'method':?0}")
    List<Permission> getByMethod(String method);
}
