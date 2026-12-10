package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Role;
import org.springframework.data.mongodb.repository.MongoRepository;

interface RoleMongoRepository extends MongoRepository<Role, String> {
}
