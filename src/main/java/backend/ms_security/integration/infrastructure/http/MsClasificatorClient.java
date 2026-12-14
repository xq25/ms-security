package backend.ms_security.integration.infrastructure.http;

import backend.ms_security.auth.application.port.out.PatientRegistrar;
import backend.ms_security.auth.domain.PatientData;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import java.util.LinkedHashMap;
import java.util.Map;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * Cliente HTTP de ms-clasificator (ADR-007). Las llamadas van por el canal interno con la cabecera secretKey
 * (ADR-015, S-10; ADR-016).
 */
@Component
public class MsClasificatorClient implements ClinicalRelationChecker, PatientRegistrar {

    private static final Logger log = LoggerFactory.getLogger(MsClasificatorClient.class);

    private final String clasificatorUrl;
    private final String secretKey;

    public MsClasificatorClient(@Value("${clasificator.url}") String clasificatorUrl,
            @Value("${ms.secret.key:}") String secretKey) {
        this.clasificatorUrl = clasificatorUrl;
        this.secretKey = secretKey;
    }

    private HttpHeaders internalHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("secretKey", this.secretKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * Valida si un usuario tiene relaciones
     * dentro del MS Clasificator.
     *
     * @param userId ID del usuario
     * @return true si tiene relaciones
     * @throws ExternalServiceException (503) si ms-clasificator no responde o la respuesta no se puede leer:
     *                                  sin saberlo no se borra el usuario (ADR-007, B-1)
     */
    @Override
    public boolean hasClinicalRelation(String userId) {
        Boolean response;
        try {
            // C-3: ms-clasificator exige secretKey en exist-relation (ADR-016)
            response = restTemplate.exchange(clasificatorUrl + "/exist-relation/" + userId, HttpMethod.GET,
                    new HttpEntity<>(internalHeaders()), Boolean.class).getBody();
        } catch (RestClientException e) {
            log.warn("Error consultando ms-clasificator: {}", e.getClass().getSimpleName());
            throw unavailable();
        }
        if (response == null) {
            log.warn("ms-clasificator respondió sin cuerpo a exist-relation");
            throw unavailable();
        }
        return response;
    }

    private static ExternalServiceException unavailable() {
        return new ExternalServiceException(
                "No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde.");
    }

    /**
     * POST {clasificator.url}/patients con {userId, document, dob, sex} (ADR-016). Un 4xx con motivo es un dato
     * rechazado (400 con ese mensaje); un 401 es un secreto mal configurado y, como un 5xx o la falta de respuesta, un 503.
     */
    @Override
    public void register(String userId, PatientData patient) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("document", patient.document());
        body.put("dob", patient.dob());
        body.put("sex", patient.sex());
        try {
            restTemplate.exchange(clasificatorUrl + "/patients", HttpMethod.POST, new HttpEntity<>(body, internalHeaders()),
                    Void.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 401) {
                log.error("ms-clasificator rechazó la secretKey al crear el paciente: revisar MS_SECRET_KEY");
                throw registrationUnavailable();
            }
            throw new InvalidRequestException(reason(e));
        } catch (RestClientException e) {
            log.warn("Error creando el paciente en ms-clasificator: {}", e.getClass().getSimpleName());
            throw registrationUnavailable();
        }
    }

    // El message del ApiResponse de ms-clasificator; si no viene, uno genérico.
    private static String reason(HttpClientErrorException e) {
        try {
            Map<?, ?> error = e.getResponseBodyAs(Map.class);
            Object message = error == null ? null : error.get("message");
            if (message instanceof String text && !text.isBlank()) return text;
        } catch (RuntimeException ignored) {
            // cuerpo que no es JSON: se usa el mensaje genérico
        }
        return "Los datos del paciente no son válidos";
    }

    private static ExternalServiceException registrationUnavailable() {
        return new ExternalServiceException("No fue posible completar el registro. Intenta más tarde.");
    }
}
