package backend.ms_security.access.application.port.out;

import backend.ms_security.access.domain.UserRole;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Puerto de persistencia de UserRole (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface UserRoleRepository {

    Optional<UserRole> findById(String id);

    /** Ids de los usuarios con al menos un rol asignado. */
    Set<String> findUserIdsWithRole();

    List<UserRole> findByUserId(String userId);

    List<UserRole> findByRoleId(String roleId);

    Optional<UserRole> findByUserIdAndRoleId(String userId, String roleId);

    UserRole save(UserRole userRole);

    void delete(UserRole userRole);

    void deleteAll(List<UserRole> userRoles);
}
