package backend.ms_security.auth.infrastructure.crypto;

import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Código del segundo factor (ADR-007). Antes estaba en JwtService. */
@Component
public class SecureRandomCodeGenerator implements SecondFactorCodeGenerator {

    private final SecureRandom random = new SecureRandom();

    // BUG CONOCIDO (S-4, fase 5): solo 10 000 valores posibles, con formato de 6 dígitos.
    @Override
    public String generate() {
        int code = random.nextInt(10000);
        return String.format("%06d", code);
    }
}
