package backend.ms_security.auth.infrastructure.jwt;

import backend.ms_security.user.domain.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.Key;
import java.util.Date;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Caracterización de JjwtTokenAdapter (ADR-005). Usa JJWT real: no hay nada que simular.
 */
class JjwtTokenAdapterTest {

    private static final long ONE_HOUR = 3_600_000L;

    private JjwtTokenAdapter jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        jwtService = newJwtService();
        user = new User("665f1c2a9b1e8a3d4c5b6a71", "Ana", "ana@test.local", "hash");
    }

    private JjwtTokenAdapter newJwtService() {
        return new JjwtTokenAdapter(ONE_HOUR);
    }

    private Claims claimsOf(String token) {
        Key key = (Key) ReflectionTestUtils.getField(jwtService, "secretKey");
        return Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();
    }

    @Nested
    @DisplayName("issue / userFrom")
    class GenerateToken {

        @Test
        @DisplayName("el token lleva id, nombre y correo, y se reconstruye el usuario sin contraseña")
        void reconstruyeUsuario() {
            String token = jwtService.issue(user);

            User fromToken = jwtService.userFrom(token).orElseThrow();

            assertEquals(user.getId(), fromToken.getId());
            assertEquals("Ana", fromToken.getName());
            assertEquals("ana@test.local", fromToken.getEmail());
            assertNull(fromToken.getPassword());
        }

        @Test
        @DisplayName("BUG CONOCIDO S-3: el token no lleva roles ni id de sesión")
        void sinRolesNiSesion() {
            Claims claims = claimsOf(jwtService.issue(user));

            assertEquals(Set.of("id", "name", "email", "sub", "iat", "exp"), claims.keySet());
        }

        @Test
        @DisplayName("vence según jwt.expiration")
        void vencimiento() {
            long before = System.currentTimeMillis();
            Date expiration = jwtService.expirationOf(jwtService.issue(user)).orElseThrow();

            long delta = expiration.getTime() - before;
            assertTrue(delta > ONE_HOUR - 5_000 && delta <= ONE_HOUR + 1_000, "delta=" + delta);
        }

        @Test
        @DisplayName("issueTemporal usa el vencimiento que se le pasa")
        void tokenTemporal() {
            long before = System.currentTimeMillis();
            Date expiration = jwtService.expirationOf(jwtService.issueTemporal(user, 300_000L)).orElseThrow();

            long delta = expiration.getTime() - before;
            assertTrue(delta > 295_000 && delta <= 301_000, "delta=" + delta);
        }
    }

    @Nested
    @DisplayName("isValid")
    class ValidateToken {

        @Test
        @DisplayName("un token recién emitido es válido")
        void valido() {
            assertTrue(jwtService.isValid(jwtService.issue(user)));
        }

        @Test
        @DisplayName("un token vencido no es válido, ni se puede reconstruir el usuario")
        void vencido() {
            String token = jwtService.issueTemporal(user, -1_000L);

            assertFalse(jwtService.isValid(token));
            assertTrue(jwtService.userFrom(token).isEmpty());
            assertTrue(jwtService.expirationOf(token).isEmpty());
        }

        @Test
        @DisplayName("un texto que no es JWT no es válido")
        void basura() {
            assertFalse(jwtService.isValid("no-es-un-jwt"));
            assertTrue(jwtService.userFrom("no-es-un-jwt").isEmpty());
        }

        @Test
        @DisplayName("BUG CONOCIDO S-2: otra instancia (otro arranque) no reconoce el token: la clave es aleatoria")
        void claveAleatoriaPorInstancia() {
            String token = jwtService.issue(user);

            JjwtTokenAdapter otherStart = newJwtService();

            assertFalse(otherStart.isValid(token));
            assertTrue(otherStart.userFrom(token).isEmpty());
        }
    }
}
