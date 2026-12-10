package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.UserRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class UserPersistenceAdapter implements UserRepository {

    private final UserMongoRepository repository;

    UserPersistenceAdapter(UserMongoRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<User> findAll() {
        return repository.findAll();
    }

    @Override
    public Optional<User> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return Optional.ofNullable(repository.getUserByEmail(email));
    }

    @Override
    public User save(User user) {
        return repository.save(user);
    }

    @Override
    public void delete(User user) {
        repository.delete(user);
    }
}
