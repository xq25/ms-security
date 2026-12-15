package backend.ms_security.access.api;

import backend.ms_security.access.application.RolePermissionService;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/role-permission")
public class RolePermissionController {

    private final RolePermissionService theService;

    public RolePermissionController(RolePermissionService theService) {
        this.theService = theService;
    }

    @GetMapping("role/{role_id}")
    public ResponseEntity<ApiResponse<List<RolePermission>>> getPermissionsByRole(@PathVariable String role_id) {
        return ResponseEntity.ok(ApiResponse.success(this.theService.getPermissionsByRole(role_id), "Permisos del rol obtenidos correctamente"));
    }

    @GetMapping("permission/{permission_id}")
    public ResponseEntity<ApiResponse<List<RolePermission>>> getRolesByPermission(@PathVariable String permission_id) {
        return ResponseEntity.ok(ApiResponse.success(this.theService.getRolesByPermission(permission_id), "Roles del permiso obtenidos correctamente"));
    }

    @PostMapping("role/{role_id}/permission/{permission_id}")
    public ResponseEntity<ApiResponse<RolePermission>> addRolePermission(
            @PathVariable String role_id, @PathVariable String permission_id) {
        return ResponseEntity.ok(ApiResponse.success(this.theService.addRolePermission(role_id, permission_id), "Permiso asignado al rol correctamente"));
    }

    @DeleteMapping("{role_permission_id}")
    public ResponseEntity<ApiResponse<Void>> removeRolePermission(@PathVariable String role_permission_id) {
        this.theService.removeRolePermission(role_permission_id);
        return ResponseEntity.ok(ApiResponse.success("Permiso removido del rol correctamente"));
    }
}
