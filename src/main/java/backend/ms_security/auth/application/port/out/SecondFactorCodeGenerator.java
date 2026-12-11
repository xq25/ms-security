package backend.ms_security.auth.application.port.out;

/** Genera el código del segundo factor que se envía por correo (ADR-007). */
public interface SecondFactorCodeGenerator {

    String generate();
}
