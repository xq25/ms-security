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
 * Caracterización de JwtService (ADR-005). Usa JJWT real: no hay nada que simular.
 */
class JwtServiceTest {

    private static final long ONE_HOUR = 3_600_000L;

    private JwtService jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        jwtService = newJwtService();
        user = new User("665f1c2a9b1e8a3d4c5b6a71", "Ana", "ana@test.local", "hash");
    }

    private JwtService newJwtService() {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "expiration", ONE_HOUR);
        return service;
    }

    private Claims claimsOf(String token) {
        Key key = (Key) ReflectionTestUtils.getField(jwtService, "secretKey");
        return Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();
    }

    @Nested
    @DisplayName("generateToken / getUserFromToken")
    class GenerateToken {

        @Test
        @DisplayName("el token lleva id, nombre y correo, y se reconstruye el usuario sin contraseña")
        void reconstruyeUsuario() {
            String token = jwtService.generateToken(user);

            User fromToken = jwtService.getUserFromToken(token);

            assertEquals(user.getId(), fromToken.getId());
            assertEquals("Ana", fromToken.getName());
            assertEquals("ana@test.local", fromToken.getEmail());
            assertNull(fromToken.getPassword());
        }

        @Test
        @DisplayName("BUG CONOCIDO S-3: el token no lleva roles ni id de sesión")
        void sinRolesNiSesion() {
            Claims claims = claimsOf(jwtService.generateToken(user));

            assertEquals(Set.of("id", "name", "email", "sub", "iat", "exp"), claims.keySet());
        }

        @Test
        @DisplayName("vence según jwt.expiration")
        void vencimiento() {
            long before = System.currentTimeMillis();
            Date expiration = jwtService.getExpirationFromToken(jwtService.generateToken(user));

            long delta = expiration.getTime() - before;
            assertTrue(delta > ONE_HOUR - 5_000 && delta <= ONE_HOUR + 1_000, "delta=" + delta);
        }

        @Test
        @DisplayName("generateTemporalToken usa el vencimiento que se le pasa")
        void tokenTemporal() {
            long before = System.currentTimeMillis();
            Date expiration = jwtService.getExpirationFromToken(jwtService.generateTemporalToken(user, 300_000L));

            long delta = expiration.getTime() - before;
            assertTrue(delta > 295_000 && delta <= 301_000, "delta=" + delta);
        }
    }

    @Nested
    @DisplayName("validateToken")
    class ValidateToken {

        @Test
        @DisplayName("un token recién emitido es válido")
        void valido() {
            assertTrue(jwtService.validateToken(jwtService.generateToken(user)));
        }

        @Test
        @DisplayName("un token vencido no es válido, ni se puede reconstruir el usuario")
        void vencido() {
            String token = jwtService.generateTemporalToken(user, -1_000L);

            assertFalse(jwtService.validateToken(token));
            assertNull(jwtService.getUserFromToken(token));
            assertNull(jwtService.getExpirationFromToken(token));
        }

        @Test
        @DisplayName("un texto que no es JWT no es válido")
        void basura() {
            assertFalse(jwtService.validateToken("no-es-un-jwt"));
            assertNull(jwtService.getUserFromToken("no-es-un-jwt"));
        }

        @Test
        @DisplayName("BUG CONOCIDO S-2: otra instancia (otro arranque) no reconoce el token: la clave es aleatoria")
        void claveAleatoriaPorInstancia() {
            String token = jwtService.generateToken(user);

            JwtService otherStart = newJwtService();

            assertFalse(otherStart.validateToken(token));
            assertNull(otherStart.getUserFromToken(token));
        }
    }

    @Nested
    @DisplayName("generateCode2FA")
    class GenerateCode2FA {

        @Test
        @DisplayName("BUG CONOCIDO S-4: 6 caracteres, pero solo 10 000 valores: siempre empieza por \"00\"")
        void soloDiezMilValores() {
            for (int i = 0; i < 2_000; i++) {
                String code = jwtService.generateCode2FA();
                assertEquals(6, code.length());
                assertTrue(code.startsWith("00"), code);
                assertTrue(Integer.parseInt(code) < 10_000, code);
            }
        }
    }
}
