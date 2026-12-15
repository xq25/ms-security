package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.application.port.out.ProfileRepository;
import org.springframework.dao.DuplicateKeyException;
import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class ProfilePersistenceAdapter implements ProfileRepository {

    private final ProfileMongoRepository repository;
    private final ReferenceBatchReader reader;

    ProfilePersistenceAdapter(ProfileMongoRepository repository, ReferenceBatchReader reader) {
        this.repository = repository;
        this.reader = reader;
    }

    @Override
    public List<Profile> findAll() {
        return reader.find(new Query(), Profile.class); // R-1: en bloque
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
    public List<Profile> findByPhoto(String photoUrl) {
        return reader.find(new Query(Criteria.where("photo").is(photoUrl)), Profile.class); // R-1: en bloque
    }

    /**
     * El índice único sobre {@code user.$id} (ADR-020) es la última barrera: si dos peticiones crean el perfil
     * del mismo usuario a la vez, la segunda llega aquí y responde 409 como la comprobación previa.
     */
    @Override
    public Profile save(Profile profile) {
        try {
            return repository.save(profile);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("El usuario ya tiene un perfil");
        }
    }

    @Override
    public void delete(Profile profile) {
        repository.delete(profile);
    }
}
