package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Role;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RoleRepository extends MongoRepository<Role, String> {
}
