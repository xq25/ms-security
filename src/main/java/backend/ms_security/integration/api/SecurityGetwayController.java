package backend.ms_security.integration.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.integration.application.SecurityGetwayService;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("getway/security/api")
public class SecurityGetwayController {

    private static final Logger log = LoggerFactory.getLogger(SecurityGetwayController.class);

    private final SecurityGetwayService theSecurityGetwayService;

    private final String SECRET_KEY_ACCESS;

    public SecurityGetwayController(SecurityGetwayService theSecurityGetwayService,
            @Value("${ms.secret.key}") String SECRET_KEY_ACCESS) {
        this.theSecurityGetwayService = theSecurityGetwayService;
        this.SECRET_KEY_ACCESS = SECRET_KEY_ACCESS;
    }

    // Comparación en tiempo constante (ADR-015, S-10).
    private boolean isInvalidSecret(String secretKey) {
        if (secretKey == null || SECRET_KEY_ACCESS == null) {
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

        ApiResponse<User> response = this.theSecurityGetwayService.findUserByEmail(email);

        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    // USER EXIST BY EMAIL
    @GetMapping("user-exist/email/{email}")
    public ResponseEntity<ApiResponse<Boolean>> userExistByEmail(@PathVariable String email, @RequestHeader(value = "secretKey", required = false) String secretKey) {

        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid secret key"));
        }

        boolean exists = this.theSecurityGetwayService.existUserByEmail(email);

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

        boolean exists = this.theSecurityGetwayService.existUserById(user_id);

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

        ApiResponse<UserRole> response = this.theSecurityGetwayService.assignDefaultRole(userId, defaultRoleKey);

        // S-8: no se registra la respuesta; su toString incluye el hash de la contraseña (ADR-015).
        log.debug("Asignación del rol por defecto '{}': éxito={}", defaultRoleKey, response.isSuccess());
        if(response.isSuccess()){
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.badRequest().body(response);
        }
    }

    @GetMapping("get-name/{userId}")
    public ResponseEntity<String> getUsernameByUserId(@PathVariable String userId, @RequestHeader(value = "secretKey", required = false) String secretKey) {
        if (isInvalidSecret(secretKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(null);
        }

        String response = this.theSecurityGetwayService.getUserNameById(userId);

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

        String response = this.theSecurityGetwayService.getUserEmailById(userId);

        return response != null
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
    }

}
