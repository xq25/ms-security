package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.application.port.out.ProfileRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class ProfilePersistenceAdapter implements ProfileRepository {

    private final ProfileMongoRepository repository;

    ProfilePersistenceAdapter(ProfileMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<Profile> findAll() {
        return repository.findAll();
    }

    @Override
    public Optional<Profile> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public Optional<Profile> findByUserId(String userId) {
        return Optional.ofNullable(repository.findProfileByUserID(userId));
    }

    @Override
    public Profile save(Profile profile) {
        return repository.save(profile);
    }

    @Override
    public void delete(Profile profile) {
        repository.delete(profile);
    }
}
