package backend.ms_security.user.application.port.out;

import backend.ms_security.user.domain.User;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de User (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface UserRepository {

    List<User> findAll();

    Optional<User> findById(String id);

    Optional<User> findByEmail(String email);

    User save(User user);

    void delete(User user);
}
