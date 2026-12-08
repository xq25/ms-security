package backend.ms_security;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Las colecciones de Atlas no cambian al mover o renombrar clases (ADR-002, invariante 1).
 */
class MongoCollectionNamesTest {

    private final MongoMappingContext context = new MongoMappingContext();

    static Stream<Arguments> collections() {
        return Stream.of(
                Arguments.of(User.class, "user"),
                Arguments.of(Profile.class, "profile"),
                Arguments.of(Session.class, "session"),
                Arguments.of(Role.class, "role"),
                Arguments.of(Permission.class, "permission"),
                Arguments.of(RolePermission.class, "rolePermission"),
                Arguments.of(UserRole.class, "userRole")
        );
    }

    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("collections")
    void coleccionFija(Class<?> type, String collection) {
        assertEquals(collection, context.getRequiredPersistentEntity(type).getCollection());
    }
}
