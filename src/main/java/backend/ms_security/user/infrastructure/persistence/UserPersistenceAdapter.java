package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.user.domain.Email;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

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
    public long count() {
        return repository.count();
    }

    @Override
    public long countExcluding(Set<String> ids) {
        return ids.isEmpty() ? repository.count() : repository.countByIdNotIn(ids);
    }

    @Override
    public List<User> findExcluding(Set<String> ids, int limit) {
        PageRequest page = PageRequest.of(0, limit, Sort.by("name"));
        return ids.isEmpty() ? repository.findAll(page).getContent() : repository.findByIdNotIn(ids, page);
    }

    @Override
    public Optional<User> findById(String id) {
        return repository.findById(id);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        // Sin correo no hay a quién buscar; {'email': null} encontraría usuarios sin el campo.
        if (email == null) return Optional.empty();
        return Optional.ofNullable(repository.getUserByEmail(Email.normalize(email)));
    }

    /**
     * El índice único sobre {@code email} (ADR-018) es la última barrera: si dos peticiones guardan
     * el mismo correo a la vez, la segunda llega aquí y responde 409 como la comprobación previa.
     * Un usuario sin correo no es un correo repetido: ese error sigue sin traducir (ADR-019 exige el correo antes).
     */
    @Override
    public User save(User user) {
        try {
            return repository.save(user);
        } catch (DuplicateKeyException e) {
            if (user.getEmail() == null) throw e;
            throw new ConflictException("El correo ya está registrado");
        }
    }

    @Override
    public void delete(User user) {
        repository.delete(user);
    }
}
