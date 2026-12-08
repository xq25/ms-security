package backend.ms_security.integration.infrastructure.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class ClasificatorService {

    private static final Logger log = LoggerFactory.getLogger(ClasificatorService.class);

    private final String clasificatorUrl;

    public ClasificatorService(@Value("${clasificator.url}") String clasificatorUrl) {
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
    public boolean existRelation(String userId) {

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