package backend.ms_security.user.api;

import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.api.dto.ChangePasswordRequest;
import backend.ms_security.user.api.dto.UserResponse;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.User;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService theUserService;

    public UserController(UserService theUserService) {
        this.theUserService = theUserService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<UserResponse>>> find() {
        List<UserResponse> users = this.theUserService.find().stream().map(UserResponse::from).toList();
        return ResponseEntity.ok(ApiResponse.success(users, "Usuarios obtenidos correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<UserResponse>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(UserResponse.from(this.theUserService.findById(id)), "Usuario encontrado"));
    }

    @GetMapping("email/{email}")
    public ResponseEntity<ApiResponse<UserResponse>> findByEmail(@PathVariable String email) {
        return ResponseEntity.ok(ApiResponse.success(UserResponse.from(this.theUserService.findByEmail(email)), "Usuario encontrado"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<UserResponse>> create(@RequestBody User newUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(UserResponse.from(this.theUserService.create(newUser)), "Usuario creado correctamente"));
    }

    /** Solo nombre y correo; la contraseña se cambia con PUT {id}/password (ADR-009, P-4). */
    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<UserResponse>> update(@PathVariable String id, @RequestBody User newUser) {
        return ResponseEntity.ok(ApiResponse.success(UserResponse.from(this.theUserService.update(id, newUser)), "Usuario actualizado correctamente"));
    }

    /** Cambia la contraseña: dueño o administrador (ADR-008, ADR-009). La usan el perfil y el reset de contraseña. */
    @PutMapping("{id}/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(@PathVariable String id, @RequestBody ChangePasswordRequest body) {
        this.theUserService.changePassword(id, body == null ? null : body.password());
        return ResponseEntity.ok(ApiResponse.success("Contraseña actualizada correctamente"));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.theUserService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Usuario eliminado correctamente"));
    }

    @PostMapping("{user_id}/profile/{profile_id}")
    public ResponseEntity<ApiResponse<Void>> addUserProfile(
            @PathVariable String user_id, @PathVariable String profile_id) {
        this.theUserService.addProfile(user_id, profile_id);
        return ResponseEntity.ok(ApiResponse.success("Perfil asociado correctamente"));
    }

    @DeleteMapping("{user_id}/profile/{profile_id}")
    public ResponseEntity<ApiResponse<Void>> deleteUserProfile(
            @PathVariable String user_id, @PathVariable String profile_id) {
        this.theUserService.removeProfile(user_id, profile_id);
        return ResponseEntity.ok(ApiResponse.success("Perfil desvinculado correctamente"));
    }

    @PostMapping("{userId}/session/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> addUserSession(
            @PathVariable String userId, @PathVariable String sessionId) {
        this.theUserService.addSession(userId, sessionId);
        return ResponseEntity.ok(ApiResponse.success("Sesión asociada correctamente"));
    }

    @DeleteMapping("{userId}/session/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> deleteUserSession(
            @PathVariable String userId, @PathVariable String sessionId) {
        this.theUserService.removeSession(userId, sessionId);
        return ResponseEntity.ok(ApiResponse.success("Sesión desvinculada correctamente"));
    }
}
