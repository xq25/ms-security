package backend.ms_security.access.application.port.out;

import backend.ms_security.access.domain.Permission;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de Permission (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface PermissionRepository {

    List<Permission> findAll();

    Optional<Permission> findById(String id);

    Optional<Permission> findByUrlAndMethod(String url, String method);

    Permission save(Permission permission);

    void delete(Permission permission);
}
