package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class RolePermissionPersistenceAdapter implements RolePermissionRepository {

    private final RolePermissionMongoRepository repository;

    RolePermissionPersistenceAdapter(RolePermissionMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<RolePermission> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public List<RolePermission> findByRoleId(String roleId) {
        return repository.getPermissionsByRole(roleId);
    }

    @Override
    public List<RolePermission> findByPermissionId(String permissionId) {
        return repository.getRolesByPermission(permissionId);
    }

    @Override
    public Optional<RolePermission> findByRoleIdAndPermissionId(String roleId, String permissionId) {
        return Optional.ofNullable(repository.getRolePermission(roleId, permissionId));
    }

    @Override
    public RolePermission save(RolePermission rolePermission) {
        return repository.save(rolePermission);
    }

    @Override
    public void delete(RolePermission rolePermission) {
        repository.delete(rolePermission);
    }

    @Override
    public void deleteAll(List<RolePermission> rolePermissions) {
        repository.deleteAll(rolePermissions);
    }
}
