package backend.ms_security.access.api;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/user-role")
public class UserRoleController {

    private final UserRoleService theUserRoleService;

    public UserRoleController(UserRoleService theUserRoleService) {
        this.theUserRoleService = theUserRoleService;
    }

    @GetMapping("user/{user_id}")
    public ResponseEntity<ApiResponse<List<UserRole>>> getRolesByUser(@PathVariable String user_id) {
        return ResponseEntity.ok(ApiResponse.success(this.theUserRoleService.getRolesByUser(user_id), "Roles del usuario obtenidos correctamente"));
    }

    @GetMapping("role/{role_id}")
    public ResponseEntity<ApiResponse<List<UserRole>>> getUsersByRole(@PathVariable String role_id) {
        return ResponseEntity.ok(ApiResponse.success(this.theUserRoleService.getUsersByRole(role_id), "Usuarios del rol obtenidos correctamente"));
    }

    @PostMapping("user/{userId}/role/{roleId}")
    public ResponseEntity<ApiResponse<UserRole>> addUserRole(@PathVariable String userId, @PathVariable String roleId) {
        return ResponseEntity.ok(ApiResponse.success(this.theUserRoleService.addUserRole(userId, roleId), "Rol asignado al usuario correctamente"));
    }

    @DeleteMapping("{userRoleId}")
    public ResponseEntity<ApiResponse<Void>> removeUserRole(@PathVariable String userRoleId) {
        this.theUserRoleService.removeUserRole(userRoleId);
        return ResponseEntity.ok(ApiResponse.success("Rol removido del usuario correctamente"));
    }
}
