package backend.ms_security.auth.application.port.out;

/** Verifica el captcha del login (ADR-007). */
public interface CaptchaVerifier {

    /** true si el captcha es válido y lo resolvió una persona. */
    boolean verify(String captchaToken);
}
