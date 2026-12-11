package backend.ms_security.integration.infrastructure.http;

import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/** Cliente HTTP de ms-clasificator (ADR-007). */
@Component
public class MsClasificatorClient implements ClinicalRelationChecker {

    private static final Logger log = LoggerFactory.getLogger(MsClasificatorClient.class);

    private final String clasificatorUrl;

    public MsClasificatorClient(@Value("${clasificator.url}") String clasificatorUrl) {
        this.clasificatorUrl = clasificatorUrl;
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
            response = restTemplate.getForObject(
                    clasificatorUrl + "/exist-relation/" + userId,
                    Boolean.class
            );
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
}