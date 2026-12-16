package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
import org.springframework.dao.DuplicateKeyException;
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
    public long count() {
        return repository.count();
    }

    @Override
    public Optional<Permission> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public List<Permission> findByMethod(String method) {
        return repository.getByMethod(method);
    }

    /** El índice único permiso_por_ruta (docker/init, ADR-010) es la última barrera: un repetido responde 409, no 500. */
    @Override
    public Permission save(Permission permission) {
        try {
            return repository.save(permission);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("El permiso con esas características ya existe");
        }
    }

    @Override
    public void delete(Permission permission) {
        repository.delete(permission);
    }
}
