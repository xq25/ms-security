package backend.ms_security.access.application.port.out;

import backend.ms_security.access.domain.Role;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de Role (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface RoleRepository {

    List<Role> findAll();

    long count();

    Optional<Role> findById(String id);

    Optional<Role> findByName(String name);

    Role save(Role role);

    void delete(Role role);
}
