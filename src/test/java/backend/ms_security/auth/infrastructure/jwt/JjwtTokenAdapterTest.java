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
    private static final String SECRET = "a".repeat(JjwtTokenAdapter.MIN_SECRET_BYTES);

    private JjwtTokenAdapter jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        jwtService = newJwtService();
        user = new User("665f1c2a9b1e8a3d4c5b6a71", "Ana", "ana@test.local", "hash");
    }

    private JjwtTokenAdapter newJwtService() {
        return new JjwtTokenAdapter(SECRET, ONE_HOUR);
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
            String token = jwtService.issue(user, "s-1");

            User fromToken = jwtService.userFrom(token).orElseThrow();

            assertEquals(user.getId(), fromToken.getId());
            assertEquals("Ana", fromToken.getName());
            assertEquals("ana@test.local", fromToken.getEmail());
            assertNull(fromToken.getPassword());
        }

        @Test
        @DisplayName("S-3 corregido: el token lleva el id de su sesión (sid), y no lleva roles")
        void conSesion() {
            Claims claims = claimsOf(jwtService.issue(user, "s-1"));

            assertEquals(Set.of("id", "name", "email", "sid", "sub", "iat", "exp"), claims.keySet());
            assertEquals("s-1", jwtService.sessionIdFrom(jwtService.issue(user, "s-1")).orElseThrow());
        }

        @Test
        @DisplayName("S-5: el token del enlace de reset lleva alcance password-reset y su id de un solo uso, pero no sesión")
        void enlaceDeReset() {
            String token = jwtService.issuePasswordResetLink(user, "jti-1", 300_000L);

            assertTrue(jwtService.isValid(token));
            assertTrue(jwtService.sessionIdFrom(token).isEmpty());
            assertEquals("jti-1", jwtService.passwordResetIdFrom(token).orElseThrow());
            assertEquals("password-reset", claimsOf(token).get("scope"));
            assertEquals(user.getId(), jwtService.userFrom(token).orElseThrow().getId());
        }

        @Test
        @DisplayName("S-5: un token de sesión no sirve como enlace de reset; uno vencido o de otra clave tampoco")
        void noEsEnlaceDeReset() {
            JjwtTokenAdapter other = new JjwtTokenAdapter("b".repeat(JjwtTokenAdapter.MIN_SECRET_BYTES), ONE_HOUR);

            assertTrue(jwtService.passwordResetIdFrom(jwtService.issue(user, "s-1")).isEmpty());
            assertTrue(jwtService.passwordResetIdFrom(jwtService.issuePasswordResetLink(user, "jti-1", -1_000L)).isEmpty());
            assertTrue(other.passwordResetIdFrom(jwtService.issuePasswordResetLink(user, "jti-1", 300_000L)).isEmpty());
            assertTrue(jwtService.passwordResetIdFrom("no-es-un-jwt").isEmpty());
        }

        @Test
        @DisplayName("sessionIdFrom: vacío con un token vencido, de otra clave o que no es JWT")
        void sessionIdInvalido() {
            JjwtTokenAdapter other = new JjwtTokenAdapter("b".repeat(JjwtTokenAdapter.MIN_SECRET_BYTES), ONE_HOUR);

            assertTrue(jwtService.sessionIdFrom("no-es-un-jwt").isEmpty());
            assertTrue(other.sessionIdFrom(jwtService.issue(user, "s-1")).isEmpty());
        }

        @Test
        @DisplayName("vence según jwt.expiration")
        void vencimiento() {
            long before = System.currentTimeMillis();
            Date expiration = jwtService.expirationOf(jwtService.issue(user, "s-1")).orElseThrow();

            long delta = expiration.getTime() - before;
            assertTrue(delta > ONE_HOUR - 5_000 && delta <= ONE_HOUR + 1_000, "delta=" + delta);
        }

        @Test
        @DisplayName("issue con vencimiento propio (sesión de reset) usa el que se le pasa y lleva el sid")
        void tokenTemporal() {
            long before = System.currentTimeMillis();
            String token = jwtService.issue(user, "s-2", 300_000L);
            Date expiration = jwtService.expirationOf(token).orElseThrow();
            assertEquals("s-2", jwtService.sessionIdFrom(token).orElseThrow());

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
            assertTrue(jwtService.isValid(jwtService.issue(user, "s-1")));
        }

        @Test
        @DisplayName("un token vencido no es válido, ni se puede reconstruir el usuario")
        void vencido() {
            String token = jwtService.issue(user, "s-1", -1_000L);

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
        @DisplayName("S-2 corregido: otra instancia (otro arranque) con la misma clave reconoce el token")
        void mismaClaveOtraInstancia() {
            String token = jwtService.issue(user, "s-1");

            JjwtTokenAdapter otherStart = newJwtService();

            assertTrue(otherStart.isValid(token));
            assertEquals(user.getId(), otherStart.userFrom(token).orElseThrow().getId());
        }

        @Test
        @DisplayName("con otra clave (rotación) el token deja de servir")
        void otraClave() {
            String token = jwtService.issue(user, "s-1");

            JjwtTokenAdapter rotated = new JjwtTokenAdapter("b".repeat(JjwtTokenAdapter.MIN_SECRET_BYTES), ONE_HOUR);

            assertFalse(rotated.isValid(token));
            assertTrue(rotated.userFrom(token).isEmpty());
        }
    }

    @Nested
    @DisplayName("jwt.secret (ADR-014, S-2)")
    class Secret {

        @Test
        @DisplayName("sin clave, vacía o con menos de 64 bytes no arranca, con un mensaje que dice cómo configurarla")
        void claveInvalida() {
            for (String secret : new String[] {null, "", "aaa", "a".repeat(JjwtTokenAdapter.MIN_SECRET_BYTES - 1)}) {
                IllegalStateException ex = assertThrows(IllegalStateException.class,
                        () -> new JjwtTokenAdapter(secret, ONE_HOUR));
                assertTrue(ex.getMessage().contains("jwt.secret") && ex.getMessage().contains("JWT_SECRET"),
                        ex.getMessage());
            }
        }

        @Test
        @DisplayName("cuenta bytes, no caracteres: 32 letras con tilde (64 bytes en UTF-8) alcanzan")
        void cuentaBytes() {
            assertDoesNotThrow(() -> new JjwtTokenAdapter("á".repeat(32), ONE_HOUR));
        }
    }
}
