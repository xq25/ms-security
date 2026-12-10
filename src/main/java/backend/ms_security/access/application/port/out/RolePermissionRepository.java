package backend.ms_security.access.application.port.out;

import backend.ms_security.access.domain.RolePermission;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de RolePermission (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface RolePermissionRepository {

    Optional<RolePermission> findById(String id);

    List<RolePermission> findByRoleId(String roleId);

    List<RolePermission> findByPermissionId(String permissionId);

    Optional<RolePermission> findByRoleIdAndPermissionId(String roleId, String permissionId);

    RolePermission save(RolePermission rolePermission);

    void delete(RolePermission rolePermission);

    void deleteAll(List<RolePermission> rolePermissions);
}
