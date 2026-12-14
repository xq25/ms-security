package backend.ms_security.integration.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.integration.application.InternalService;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Rutas para otros microservicios, protegidas con la cabecera secretKey (ADR-015). Antes: SecurityGetwayController.
 * La ruta conserva el error ortográfico "getway": ms-clasificator la usa (plan 7.1); corregirla es una mejora futura
 * (plan, sección 10). Los errores de dominio responden 400 en el GlobalExceptionHandler (InvalidRequestException).
 */
@RestController
@RequestMapping("getway/security/api")
public class InternalController {

    private static final Logger log = LoggerFactory.getLogger(InternalController.class);

    private final InternalService internalService;

    private final String SECRET_KEY_ACCESS;

    /**
     * @throws IllegalStateException si ms.secret.key falta o está vacía (ADR-015, S-10): el servicio no arranca, en lugar
     *                               de arrancar y responder 401 a todas las llamadas de ms-clasificator
     */
    public InternalController(InternalService internalService,
            @Value("${ms.secret.key:}") String SECRET_KEY_ACCESS) {
        if (SECRET_KEY_ACCESS == null || SECRET_KEY_ACCESS.isBlank()) {
            throw new IllegalStateException("ms.secret.key es obligatoria: es el secreto que comparte ms-clasificator para"
                    + " las rutas internas. Configúralo con la variable de entorno MS_SECRET_KEY (el mismo valor en ambos servicios)");
        }
        this.internalService = internalService;
        this.SECRET_KEY_ACCESS = SECRET_KEY_ACCESS;
    }

    // Comparación en tiempo constante (ADR-015, S-10).
    private boolean isInvalidSecret(String secretKey) {
        if (secretKey == null) {
            return true;
        }
        return !MessageDigest.isEqual(
                secretKey.getBytes(StandardCharsets.UTF_8),
                SECRET_KEY_ACCESS.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("user/email/{email}")
    public ResponseEntity<ApiResponse<User>> findByEmail(@PathVariable String email, @RequestHeader(value = "secretKey", required = false) String secretKey) {

        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid secret key"));
        }

        return this.internalService.findUserByEmail(email)
                .map(user -> ResponseEntity.ok(ApiResponse.success(user, "Usuario encontrado")))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("Usuario no encontrado")));
    }

    // USER EXIST BY EMAIL
    @GetMapping("user-exist/email/{email}")
    public ResponseEntity<ApiResponse<Boolean>> userExistByEmail(@PathVariable String email, @RequestHeader(value = "secretKey", required = false) String secretKey) {

        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid secret key"));
        }

        boolean exists = this.internalService.existUserByEmail(email);

        return ResponseEntity.ok(
                ApiResponse.success(exists, "Validación completada")
        );
    }

    // EXIST USER BY ID
    @GetMapping("{user_id}/exist")
    public ResponseEntity<ApiResponse<Boolean>> existUser(@PathVariable String user_id, @RequestHeader(value = "secretKey", required = false) String secretKey) {

        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid secret key"));
        }

        boolean exists = this.internalService.existUserById(user_id);

        return ResponseEntity.ok(
                ApiResponse.success(exists, "Validación completada")
        );
    }

    // ASSING DEFAULT ROLE, SOLO LOS CONTEMPLADOS DENTRO DE ESTE SISTEMA
    @PostMapping("{userId}/assign-role/{defaultRoleKey}")
    public ResponseEntity<ApiResponse<UserRole>> assingDefaultRole(@PathVariable String userId, @PathVariable String defaultRoleKey,
                                                                   @RequestHeader(value = "secretKey", required = false) String secretKey){
        // Misma validación que las demás rutas internas (ADR-015, S-14).
        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid secret key"));
        }

        UserRole assigned = this.internalService.assignDefaultRole(userId, defaultRoleKey);

        // S-8: no se registra el UserRole; su toString incluye el hash de la contraseña (ADR-015).
        log.debug("Rol por defecto '{}' asignado", defaultRoleKey);
        return ResponseEntity.ok(ApiResponse.success(assigned, "Rol asignado al usuario correctamente"));
    }

    @GetMapping("get-name/{userId}")
    public ResponseEntity<String> getUsernameByUserId(@PathVariable String userId, @RequestHeader(value = "secretKey", required = false) String secretKey) {
        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(null);
        }

        String response = this.internalService.getUserNameById(userId);

        return response != null
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
    }

    @GetMapping("get-email/{userId}")
    public ResponseEntity<String> getEmailByUserId(@PathVariable String userId, @RequestHeader(value = "secretKey", required = false) String secretKey) {
        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(null);
        }

        String response = this.internalService.getUserEmailById(userId);

        return response != null
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
    }

}
