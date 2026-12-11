package backend.ms_security.auth.infrastructure.http;

import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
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

    /**
     * Valida el captchaToken contra la API de Google reCAPTCHA v3.
     * Retorna true si el score es >= 0.5 (considerado humano).
     */
    @Override
    public boolean verify(String captchaToken) {
        try {
            RestTemplate restTemplate = new RestTemplate();

            String url = VERIFY_URL
                    + "?secret=" + secretKey
                    + "&response=" + captchaToken;

            // Google responde con un objeto JSON
            Map response = restTemplate.postForObject(url, null, Map.class);

            if (response == null) return false;

            boolean success = (Boolean) response.get("success");
            if (!success) return false;

            // v3 devuelve un score — 1.0 es humano, 0.0 es bot
            // Usamos 0.5 como umbral mínimo
            double score = (Double) response.get("score");

            return score >= 0.5;

        } catch (Exception e) {
            log.warn("Error validando captcha: {}", e.getMessage());
            return false;
        }
    }
}