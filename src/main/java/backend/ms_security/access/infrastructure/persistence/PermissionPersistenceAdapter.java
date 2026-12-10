package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.application.port.out.PermissionRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class PermissionPersistenceAdapter implements PermissionRepository {

    private final PermissionMongoRepository repository;

    PermissionPersistenceAdapter(PermissionMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Permission> findAll() {
        return repository.findAll();
    }

    @Override
    public Optional<Permission> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public Optional<Permission> findByUrlAndMethod(String url, String method) {
        return Optional.ofNullable(repository.getPermission(url, method));
    }

    @Override
    public Permission save(Permission permission) {
        return repository.save(permission);
    }

    @Override
    public void delete(Permission permission) {
        repository.delete(permission);
    }
}
