package backend.ms_security.auth.infrastructure.crypto;

import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Código del segundo factor (ADR-007). Antes estaba en JwtService. */
@Component
public class SecureRandomCodeGenerator implements SecondFactorCodeGenerator {

    private final SecureRandom random = new SecureRandom();

    /** 6 dígitos reales: 000000 a 999999, un millón de valores (ADR-014, S-4). */
    @Override
    public String generate() {
        int code = random.nextInt(1_000_000);
        return String.format("%06d", code);
    }
}
