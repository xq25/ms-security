package backend.ms_security.integration.infrastructure.http;

import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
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
     */
    @Override
    public boolean hasClinicalRelation(String userId) {

        try {

            Boolean response = restTemplate.getForObject(
                    clasificatorUrl + "/exist-relation/" + userId,
                    Boolean.class
            );

            return Boolean.TRUE.equals(response);

        } catch (Exception e) {

            log.warn("Error consultando ms-clasificator: {}", e.getMessage());
            return false;
        }
    }
}