package backend.ms_security.user.infrastructure.persistence;

import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static backend.ms_security.support.DomainAssertions.assertConflict;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Correo único y normalizado en la persistencia de usuarios (ADR-018, B-6). */
@ExtendWith(MockitoExtension.class)
class UserPersistenceAdapterTest {

    @Mock private UserMongoRepository repository;
    @InjectMocks private UserPersistenceAdapter adapter;

    @Test
    @DisplayName("findByEmail busca el correo normalizado: login, reset, OAuth y getway encuentran \"Ana@Test.local \"")
    void buscaNormalizado() {
        User ana = new User("1", "Ana", "ana@test.local", "hash");
        when(repository.getUserByEmail("ana@test.local")).thenReturn(ana);

        assertSame(ana, adapter.findByEmail(" Ana@Test.LOCAL").orElseThrow());
    }

    @Test
    @DisplayName("findByEmail(null) no consulta: {'email': null} encontraría usuarios sin correo")
    void sinCorreo() {
        assertTrue(adapter.findByEmail(null).isEmpty());
        verify(repository, never()).getUserByEmail(any());
    }

    @Test
    @DisplayName("si el índice único rechaza el correo (dos peticiones a la vez) responde 409 como la comprobación previa")
    void duplicadoDelIndice() {
        when(repository.save(any(User.class))).thenThrow(new DuplicateKeyException("E11000 duplicate key"));

        assertConflict("El correo ya está registrado",
                () -> adapter.save(new User(null, "Ana", "ana@test.local", "hash")));
    }

    @Test
    @DisplayName("ADR-019: un duplicado sin correo no se presenta como \"correo ya registrado\"")
    void duplicadoSinCorreo() {
        when(repository.save(any(User.class))).thenThrow(new DuplicateKeyException("E11000 duplicate key"));

        assertThrows(DuplicateKeyException.class, () -> adapter.save(new User(null, "x", null, "hash")));
    }
}
