package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.MongoOperations;
import backend.ms_security.shared.domain.exception.ConflictException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class RolePermissionPersistenceAdapter implements RolePermissionRepository {

    private final RolePermissionMongoRepository repository;
    private final ReferenceBatchReader reader;
    private final MongoOperations mongo;

    RolePermissionPersistenceAdapter(RolePermissionMongoRepository repository, ReferenceBatchReader reader,
            MongoOperations mongo) {
        this.repository = repository;
        this.reader = reader;
        this.mongo = mongo;
    }

    @Override
    public Optional<RolePermission> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public List<RolePermission> findByRoleId(String roleId) {
        return reader.find(new Query(Criteria.where("role.$id").is(new ObjectId(roleId))), RolePermission.class); // R-1: en bloque
    }

    @Override
    public List<RolePermission> findByPermissionId(String permissionId) {
        return reader.find(new Query(Criteria.where("permission.$id").is(new ObjectId(permissionId))), RolePermission.class); // R-1: en bloque
    }

    @Override
    public Optional<RolePermission> findByRoleIdAndPermissionId(String roleId, String permissionId) {
        return Optional.ofNullable(repository.getRolePermission(roleId, permissionId));
    }

    /** R-1: una sola consulta de existencia, sin cargar documentos ni sus referencias. */
    @Override
    public boolean existsByRoleIdsAndPermissionIds(List<String> roleIds, List<String> permissionIds) {
        List<ObjectId> roles = objectIds(roleIds);
        List<ObjectId> permissions = objectIds(permissionIds);
        if (roles.isEmpty() || permissions.isEmpty()) return false;
        return mongo.exists(new Query(Criteria.where("role.$id").in(roles)
                .and("permission.$id").in(permissions)), "rolePermission");
    }

    private static List<ObjectId> objectIds(List<String> ids) {
        return ids == null ? List.of() : ids.stream().filter(id -> id != null && ObjectId.isValid(id)).map(ObjectId::new).toList();
    }

    /** El índice único rol_permiso_unico (docker/init, ADR-010) es la última barrera: un repetido responde 409, no 500. */
    @Override
    public RolePermission save(RolePermission rolePermission) {
        try {
            return repository.save(rolePermission);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("El rol ya tiene ese permiso");
        }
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
