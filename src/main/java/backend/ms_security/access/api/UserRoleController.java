package backend.ms_security.access.api;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
        ApiResponse<List<UserRole>> response = this.theUserRoleService.getRolesByUser(user_id);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @GetMapping("role/{role_id}")
    public ResponseEntity<ApiResponse<List<UserRole>>> getUsersByRole(@PathVariable String role_id) {
        ApiResponse<List<UserRole>> response = this.theUserRoleService.getUsersByRole(role_id);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @PostMapping("user/{userId}/role/{roleId}")
    public ResponseEntity<ApiResponse<UserRole>> addUserRole(@PathVariable String userId, @PathVariable String roleId) {
        ApiResponse<UserRole> response = this.theUserRoleService.addUserRole(userId, roleId);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @DeleteMapping("{userRoleId}")
    public ResponseEntity<ApiResponse<Void>> removeUserRole(@PathVariable String userRoleId) {
        ApiResponse<Void> response = this.theUserRoleService.removeUserRole(userRoleId);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }
}