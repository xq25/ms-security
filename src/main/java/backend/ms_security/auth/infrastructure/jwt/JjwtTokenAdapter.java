package backend.ms_security.auth.infrastructure.jwt;

import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.user.domain.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Tokens de sesión con JJWT (ADR-007). Una sola clase implementa los dos puertos porque
 * emisor y verificador deben compartir la clave de firma.
 */
@Component
public class JjwtTokenAdapter implements TokenIssuer, TokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(JjwtTokenAdapter.class);

    /** Expiración por defecto en milisegundos. */
    private final Long expiration;

    /** HS512 necesita una clave de al menos 512 bits. */
    static final int MIN_SECRET_BYTES = 64;

    // Clave estable desde la configuración (ADR-014, S-2): los tokens sobreviven a un reinicio y sirven en varias
    // instancias. Rotarla (cambiar jwt.secret) cierra todas las sesiones.
    private final Key secretKey;

    /**
     * @throws IllegalStateException si jwt.secret falta o tiene menos de 64 bytes: el servicio no arranca
     */
    public JjwtTokenAdapter(@Value("${jwt.secret:}") String secret, @Value("${jwt.expiration}") Long expiration) {
        this.secretKey = signingKey(secret);
        this.expiration = expiration;
    }

    private static Key signingKey(String secret) {
        byte[] bytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("jwt.secret debe tener al menos " + MIN_SECRET_BYTES
                    + " bytes para HS512 (tiene " + bytes.length + "). Configúralo con la variable de entorno"
                    + " JWT_SECRET; por ejemplo: openssl rand -base64 64");
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    /** Claim con el id de la sesión (ADR-014, S-3). */
    static final String SESSION_ID_CLAIM = "sid";

    @Override
    public String issue(User user, String sessionId) {
        return buildToken(user, sessionId, expiration);
    }

    /** Claim de alcance del enlace de recuperar contraseña (ADR-014, S-5). */
    static final String SCOPE_CLAIM = "scope";
    static final String PASSWORD_RESET_SCOPE = "password-reset";

    @Override
    public String issue(User user, String sessionId, long expirationMs) {
        return buildToken(user, sessionId, expirationMs);
    }

    @Override
    public String issuePasswordResetLink(User user, String resetId, long expirationMs) {
        Map<String, Object> claims = baseClaims(user);
        claims.put(SCOPE_CLAIM, PASSWORD_RESET_SCOPE);
        return sign(claims, user, expirationMs, resetId);
    }

    private String buildToken(User user, String sessionId, long expirationMs) {
        Map<String, Object> claims = baseClaims(user);
        if (sessionId != null) {
            claims.put(SESSION_ID_CLAIM, sessionId);
        }
        return sign(claims, user, expirationMs, null);
    }

    private static Map<String, Object> baseClaims(User user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("id", user.getId());
        claims.put("name", user.getName());
        claims.put("email", user.getEmail());
        return claims;
    }

    private String sign(Map<String, Object> claims, User user, long expirationMs, String tokenId) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(user.getName())
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .setId(tokenId)
                .signWith(secretKey)
                .compact();
    }

    @Override
    public Optional<String> sessionIdFrom(String token) {
        try {
            return Optional.ofNullable(parse(token).getBody().get(SESSION_ID_CLAIM, String.class));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> passwordResetIdFrom(String token) {
        try {
            Claims claims = parse(token).getBody();
            if (!PASSWORD_RESET_SCOPE.equals(claims.get(SCOPE_CLAIM, String.class))) {
                return Optional.empty();
            }
            return Optional.ofNullable(claims.getId());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Date> expirationOf(String token) {
        try {
            return Optional.ofNullable(parse(token).getBody().getExpiration());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean isValid(String token) {
        try {
            // JJWT ya rechaza los tokens expirados; se conserva la comprobación explícita.
            return !parse(token).getBody().getExpiration().before(new Date());
        } catch (SignatureException ex) {
            log.warn("Firma de JWT inválida");
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public Optional<User> userFrom(String token) {
        try {
            Claims claims = parse(token).getBody();
            User user = new User();
            user.setId((String) claims.get("id"));
            user.setName((String) claims.get("name"));
            user.setEmail((String) claims.get("email"));
            return Optional.of(user);
        } catch (Exception e) {
            // Token inválido o expirado.
            return Optional.empty();
        }
    }

    private Jws<Claims> parse(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .build()
                .parseClaimsJws(token);
    }
}
