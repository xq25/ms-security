package backend.ms_security.access.application.port.out;

import backend.ms_security.access.domain.Permission;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de Permission (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface PermissionRepository {

    List<Permission> findAll();

    long count();

    Optional<Permission> findById(String id);

    /** Los permisos de un método HTTP, para compararlos por patrón (ADR-013). */
    List<Permission> findByMethod(String method);

    Permission save(Permission permission);

    void delete(Permission permission);
}
