package backend.ms_security.access.api;

import backend.ms_security.access.application.AuthorizationDecision;
import backend.ms_security.access.application.AuthorizationResult;
import backend.ms_security.access.application.AuthorizationService;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.shared.api.BearerToken;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Decisión de acceso para el front y para ms-clasificator (ADR-014). Antes estaba en SecurityController.
 * Rutas públicas: el SecurityInterceptor no corre aquí, así que el token se lee de la cabecera.
 * Siempre responden 200; la decisión va en data (contrato con ms-clasificator, plan 7.1).
 */
@RestController
@CrossOrigin // igual que SecurityController, de donde vienen estas rutas
@RequestMapping("/api/public/security")
public class AuthorizeController {

    private final AuthorizationService authorizationService;

    public AuthorizeController(AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    // PERMISSIONS VALIDATION: lo usa el front para mostrar u ocultar secciones del menú.
    @PostMapping("permissions-validation")
    public ResponseEntity<ApiResponse<Boolean>> permissionsValidation(final HttpServletRequest request,
                                                                      @RequestBody Permission permissionData) {
        ValidationResult result = this.evaluate(request, permissionData).getResult();

        if (result == ValidationResult.PERMISSION_DENIED) {
            return ResponseEntity.ok(ApiResponse.success(false, "Permiso denegado"));
        } else if (result == ValidationResult.INVALID_TOKEN) {
            return ResponseEntity.ok(ApiResponse.success(false, "Token inválido o usuario no encontrado"));
        }
        return ResponseEntity.ok(ApiResponse.success(true, "Permiso concedido"));
    }

    // AUTHORIZE (ADR-014): misma regla que permissions-validation, y además devuelve userId y roles.
    @PostMapping("authorize")
    public ResponseEntity<ApiResponse<AuthorizationResult>> authorize(final HttpServletRequest request,
                                                                      @RequestBody Permission permissionData) {
        AuthorizationDecision decision = this.evaluate(request, permissionData);
        String userId = decision.getUser() != null ? decision.getUser().getId() : null;
        AuthorizationResult data = new AuthorizationResult(
                decision.getResult() == ValidationResult.SUCCESS,
                userId,
                decision.getRoleNames()
        );

        if (decision.getResult() == ValidationResult.PERMISSION_DENIED) {
            return ResponseEntity.ok(ApiResponse.success(data, "Permiso denegado"));
        } else if (decision.getResult() == ValidationResult.INVALID_TOKEN) {
            return ResponseEntity.ok(ApiResponse.success(data, "Token inválido o usuario no encontrado"));
        }
        return ResponseEntity.ok(ApiResponse.success(data, "Permiso concedido"));
    }

    private AuthorizationDecision evaluate(HttpServletRequest request, Permission permissionData) {
        return this.authorizationService.evaluate(
                BearerToken.from(request), permissionData.getUrl(), permissionData.getMethodValue());
    }
}
