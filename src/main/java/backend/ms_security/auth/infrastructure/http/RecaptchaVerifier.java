package backend.ms_security.auth.infrastructure.http;

import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/** Verifica el captcha con Google reCAPTCHA v3 (ADR-007). */
@Component
public class RecaptchaVerifier implements CaptchaVerifier {

    private static final Logger log = LoggerFactory.getLogger(RecaptchaVerifier.class);

    private final String secretKey;

    public RecaptchaVerifier(@Value("${captcha.key}") String secretKey) {
        this.secretKey = secretKey;
    }

    private static final String VERIFY_URL =
            "https://www.google.com/recaptcha/api/siteverify";

    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * Valida el captchaToken contra la API de Google reCAPTCHA v3.
     * Retorna true si el score es >= 0.5 (considerado humano), false si Google lo rechaza.
     *
     * @throws ExternalServiceException (503) si Google no responde o la respuesta no se puede leer (ADR-007)
     */
    @Override
    public boolean verify(String captchaToken) {
        String url = VERIFY_URL
                + "?secret=" + secretKey
                + "&response=" + captchaToken;

        Map<?, ?> response;
        try {
            // Google responde con un objeto JSON
            response = restTemplate.postForObject(url, null, Map.class);
        } catch (RestClientException e) {
            // Solo el tipo de error: la URL lleva la clave secreta (S-8).
            log.warn("Error validando captcha: {}", e.getClass().getSimpleName());
            throw unavailable();
        }

        if (response == null || !(response.get("success") instanceof Boolean success)) {
            log.warn("Respuesta de reCAPTCHA ilegible");
            throw unavailable();
        }
        if (!success) {
            return false;
        }

        // v3 devuelve un score — 1.0 es humano, 0.0 es bot
        // Usamos 0.5 como umbral mínimo
        if (!(response.get("score") instanceof Number score)) {
            log.warn("Respuesta de reCAPTCHA sin score");
            throw unavailable();
        }
        return score.doubleValue() >= 0.5;
    }

    private static ExternalServiceException unavailable() {
        return new ExternalServiceException("No fue posible validar el captcha. Intenta más tarde.");
    }
}