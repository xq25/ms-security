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

    /** Si alguno de los roles tiene alguno de los permisos (R-1, ADR-013: una sola consulta). */
    boolean existsByRoleIdsAndPermissionIds(List<String> roleIds, List<String> permissionIds);

    RolePermission save(RolePermission rolePermission);

    void delete(RolePermission rolePermission);

    void deleteAll(List<RolePermission> rolePermissions);
}
