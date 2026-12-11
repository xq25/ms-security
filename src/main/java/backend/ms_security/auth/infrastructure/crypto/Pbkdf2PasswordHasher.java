package backend.ms_security.auth.infrastructure.crypto;

import backend.ms_security.auth.application.port.out.PasswordHasher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Contraseñas con PBKDF2-HMAC-SHA256 (ADR-012, S-6), solo con el JDK.
 *
 * <p>Formato guardado: {@code pbkdf2-sha256$<iteraciones>$<sal Base64>$<hash Base64>}. Guardar las iteraciones
 * permite subirlas sin romper los hashes viejos: {@link #needsRehash} los señala y el login los rehashea.
 *
 * <p>Migración (ADR-012, punto 3): mientras exista la base actual, también verifica los hashes SHA-256 sin sal
 * (64 caracteres hexadecimales) y los marca para rehashear. Se retira cuando el despliegue use la base nueva.
 */
@Component
public class Pbkdf2PasswordHasher implements PasswordHasher {

    static final String PREFIX = "pbkdf2-sha256";
    static final int DEFAULT_ITERATIONS = 600_000;
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private static final Pattern LEGACY_SHA256 = Pattern.compile("[0-9a-f]{64}");

    private final int iterations;
    private final SecureRandom random = new SecureRandom();

    public Pbkdf2PasswordHasher(@Value("${password.pbkdf2.iterations:" + DEFAULT_ITERATIONS + "}") int iterations) {
        if (iterations < 1) {
            throw new IllegalStateException("password.pbkdf2.iterations debe ser mayor que 0 (tiene " + iterations + ")");
        }
        this.iterations = iterations;
    }

    @Override
    public String hash(String rawPassword) {
        Objects.requireNonNull(rawPassword, "rawPassword");
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        byte[] hash = pbkdf2(rawPassword, salt, iterations);
        Base64.Encoder b64 = Base64.getEncoder();
        return PREFIX + "$" + iterations + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(hash);
    }

    /** Falso si alguno es null o el hash guardado no tiene un formato conocido. Compara en tiempo constante. */
    @Override
    public boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null) {
            return false;
        }
        if (isLegacySha256(storedHash)) {
            return MessageDigest.isEqual(sha256Hex(rawPassword).getBytes(StandardCharsets.US_ASCII),
                    storedHash.getBytes(StandardCharsets.US_ASCII));
        }
        Parsed parsed = Parsed.of(storedHash);
        if (parsed == null) {
            return false;
        }
        return MessageDigest.isEqual(pbkdf2(rawPassword, parsed.salt(), parsed.iterations()), parsed.hash());
    }

    /** true si es un SHA-256 viejo o un PBKDF2 con menos iteraciones que las configuradas. */
    @Override
    public boolean needsRehash(String storedHash) {
        if (storedHash == null) {
            return false;
        }
        if (isLegacySha256(storedHash)) {
            return true;
        }
        Parsed parsed = Parsed.of(storedHash);
        return parsed != null && parsed.iterations() < iterations;
    }

    private static boolean isLegacySha256(String storedHash) {
        return LEGACY_SHA256.matcher(storedHash).matches();
    }

    private static byte[] pbkdf2(String rawPassword, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(rawPassword.toCharArray(), salt, iterations, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(ALGORITHM + " no está disponible", e);
        } finally {
            spec.clearPassword();
        }
    }

    // Solo para verificar los hashes de la base actual (ADR-012, punto 3).
    private static String sha256Hex(String rawPassword) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }

    private record Parsed(int iterations, byte[] salt, byte[] hash) {

        /** null si no tiene el formato pbkdf2-sha256$iteraciones$sal$hash. */
        static Parsed of(String storedHash) {
            String[] parts = storedHash.split("\\$");
            if (parts.length != 4 || !PREFIX.equals(parts[0])) {
                return null;
            }
            try {
                int iterations = Integer.parseInt(parts[1]);
                byte[] salt = Base64.getDecoder().decode(parts[2]);
                byte[] hash = Base64.getDecoder().decode(parts[3]);
                return iterations < 1 || salt.length == 0 || hash.length == 0 ? null : new Parsed(iterations, salt, hash);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }
}
