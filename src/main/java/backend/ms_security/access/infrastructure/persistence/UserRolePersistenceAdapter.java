package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import backend.ms_security.shared.domain.exception.ConflictException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
class UserRolePersistenceAdapter implements UserRoleRepository {

    private final UserRoleMongoRepository repository;
    private final ReferenceBatchReader reader;
    private final MongoOperations mongo;

    UserRolePersistenceAdapter(UserRoleMongoRepository repository, ReferenceBatchReader reader, MongoOperations mongo) {
        this.repository = repository;
        this.reader = reader;
        this.mongo = mongo;
    }

    @Override
    public Set<String> findUserIdsWithRole() {
        // distinct sobre el id del @DBRef: no carga las asignaciones ni resuelve sus referencias
        return this.mongo.findDistinct(new Query(), "user.$id", this.mongo.getCollectionName(UserRole.class), ObjectId.class)
                .stream().map(ObjectId::toHexString).collect(Collectors.toSet());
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

    /** El índice único usuario_rol_unico (docker/init, ADR-010) es la última barrera: un repetido responde 409, no 500. */
    @Override
    public UserRole save(UserRole userRole) {
        try {
            return repository.save(userRole);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("El usuario ya tiene asignado este rol");
        }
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
