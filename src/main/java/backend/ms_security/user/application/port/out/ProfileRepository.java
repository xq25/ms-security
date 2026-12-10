package backend.ms_security.user.application.port.out;

import backend.ms_security.user.domain.Profile;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de Profile (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface ProfileRepository {

    List<Profile> findAll();

    Optional<Profile> findById(String id);

    Optional<Profile> findByUserId(String userId);

    Profile save(Profile profile);

    void delete(Profile profile);
}
