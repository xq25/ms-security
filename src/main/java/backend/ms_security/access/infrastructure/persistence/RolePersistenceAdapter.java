package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class RolePersistenceAdapter implements RoleRepository {

    private final RoleMongoRepository repository;

    RolePersistenceAdapter(RoleMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Role> findAll() {
        return repository.findAll();
    }

    @Override
    public long count() {
        return repository.count();
    }

    @Override
    public Optional<Role> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public Optional<Role> findByName(String name) {
        return repository.findByName(name);
    }

    /** El índice único rol_por_nombre (docker/init, ADR-010) es la última barrera: un repetido responde 409, no 500. */
    @Override
    public Role save(Role role) {
        try {
            return repository.save(role);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("Ya existe un rol con ese nombre");
        }
    }

    @Override
    public void delete(Role role) {
        repository.delete(role);
    }
}
