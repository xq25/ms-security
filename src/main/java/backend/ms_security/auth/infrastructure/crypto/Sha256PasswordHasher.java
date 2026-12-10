package backend.ms_security.auth.infrastructure.crypto;

import backend.ms_security.auth.application.port.out.PasswordHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * SHA-256 sin sal, como hasta ahora (ADR-007). BUG CONOCIDO (S-6): se reemplaza por PBKDF2 en la
 * fase 5 (ADR-012).
 */
@Component
public class Sha256PasswordHasher implements PasswordHasher {

    private static final Logger log = LoggerFactory.getLogger(Sha256PasswordHasher.class);

    @Override
    public String hash(String rawPassword) {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 no está disponible", e);
            return null;
        }
        byte[] hash = md.digest(rawPassword.getBytes());
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Override
    public boolean matches(String rawPassword, String hashedPassword) {
        return hashedPassword.equals(hash(rawPassword));
    }
}
