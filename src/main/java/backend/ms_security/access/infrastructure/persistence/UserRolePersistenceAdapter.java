package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class UserRolePersistenceAdapter implements UserRoleRepository {

    private final UserRoleMongoRepository repository;
    private final ReferenceBatchReader reader;

    UserRolePersistenceAdapter(UserRoleMongoRepository repository, ReferenceBatchReader reader) {
        this.repository = repository;
        this.reader = reader;
    }

    @Override
    public Optional<UserRole> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public List<UserRole> findByUserId(String userId) {
        return reader.find(new Query(Criteria.where("user.$id").is(new ObjectId(userId))), UserRole.class); // R-1: en bloque
    }

    @Override
    public List<UserRole> findByRoleId(String roleId) {
        return reader.find(new Query(Criteria.where("role.$id").is(new ObjectId(roleId))), UserRole.class); // R-1: en bloque
    }

    @Override
    public Optional<UserRole> findByUserIdAndRoleId(String userId, String roleId) {
        return Optional.ofNullable(repository.getByUserIdAndRoleId(userId, roleId));
    }

    @Override
    public UserRole save(UserRole userRole) {
        return repository.save(userRole);
    }

    @Override
    public void delete(UserRole userRole) {
        repository.delete(userRole);
    }

    @Override
    public void deleteAll(List<UserRole> userRoles) {
        repository.deleteAll(userRoles);
    }
}
