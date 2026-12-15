package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.user.domain.Profile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static backend.ms_security.support.DomainAssertions.assertConflict;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Un perfil por usuario en la persistencia (ADR-020, B-8). */
@ExtendWith(MockitoExtension.class)
class ProfilePersistenceAdapterTest {

    @Mock private ProfileMongoRepository repository;
    @InjectMocks private ProfilePersistenceAdapter adapter;

    @Test
    @DisplayName("si el índice único rechaza el perfil (dos peticiones a la vez) responde 409 como la comprobación previa")
    void duplicadoDelIndice() {
        when(repository.save(any(Profile.class))).thenThrow(new DuplicateKeyException("E11000 duplicate key"));

        assertConflict("El usuario ya tiene un perfil", () -> adapter.save(new Profile(null, "300", null)));
    }
}
