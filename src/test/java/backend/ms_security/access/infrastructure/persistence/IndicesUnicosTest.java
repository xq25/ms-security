package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;

import static backend.ms_security.support.DomainAssertions.assertConflict;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Los índices únicos de docker/init (ADR-010) son la última barrera: un repetido responde 409, no 500. */
class IndicesUnicosTest {

    private static final DuplicateKeyException DUP = new DuplicateKeyException("E11000");

    @Test
    @DisplayName("permiso repetido (permiso_por_ruta) → 409")
    void permiso() {
        var repository = mock(PermissionMongoRepository.class);
        when(repository.save(any())).thenThrow(DUP);
        assertConflict("El permiso con esas características ya existe",
                () -> new PermissionPersistenceAdapter(repository).save(new Permission()));
    }

    @Test
    @DisplayName("rol repetido (rol_por_nombre) → 409")
    void rol() {
        var repository = mock(RoleMongoRepository.class);
        when(repository.save(any())).thenThrow(DUP);
        assertConflict("Ya existe un rol con ese nombre", () -> new RolePersistenceAdapter(repository).save(new Role()));
    }

    @Test
    @DisplayName("permiso repetido en un rol (rol_permiso_unico) → 409")
    void rolPermiso() {
        var repository = mock(RolePermissionMongoRepository.class);
        when(repository.save(any())).thenThrow(DUP);
        assertConflict("El rol ya tiene ese permiso", () -> new RolePermissionPersistenceAdapter(repository,
                mock(ReferenceBatchReader.class), mock(MongoOperations.class)).save(new RolePermission()));
    }

    @Test
    @DisplayName("rol repetido en un usuario (usuario_rol_unico) → 409")
    void usuarioRol() {
        var repository = mock(UserRoleMongoRepository.class);
        when(repository.save(any())).thenThrow(DUP);
        assertConflict("El usuario ya tiene asignado este rol",
                () -> new UserRolePersistenceAdapter(repository, mock(ReferenceBatchReader.class), mock(MongoOperations.class)).save(new UserRole()));
    }
}
