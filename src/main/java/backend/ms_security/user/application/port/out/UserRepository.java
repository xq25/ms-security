package backend.ms_security.user.application.port.out;

import backend.ms_security.user.domain.User;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Puerto de persistencia de User (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface UserRepository {

    List<User> findAll();

    long count();

    /** Usuarios cuyo id no está en {@code ids} (resumen de seguridad: usuarios sin rol). */
    long countExcluding(Set<String> ids);

    /** Los primeros {@code limit} usuarios cuyo id no está en {@code ids}, por nombre. */
    List<User> findExcluding(Set<String> ids, int limit);

    Optional<User> findById(String id);

    Optional<User> findByEmail(String email);

    User save(User user);

    void delete(User user);
}
