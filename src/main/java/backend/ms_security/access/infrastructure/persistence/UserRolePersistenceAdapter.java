package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class UserRolePersistenceAdapter implements UserRoleRepository {

    private final UserRoleMongoRepository repository;

    UserRolePersistenceAdapter(UserRoleMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<UserRole> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public List<UserRole> findByUserId(String userId) {
        return repository.getRolesByUser(userId);
    }

    @Override
    public List<UserRole> findByRoleId(String roleId) {
        return repository.getUsersByRole(roleId);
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
