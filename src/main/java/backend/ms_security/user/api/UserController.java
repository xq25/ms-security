package backend.ms_security.user.api;

import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.User;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService theUserService;

    public UserController(UserService theUserService) {
        this.theUserService = theUserService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<User>>> find() {
        return ResponseEntity.ok(this.theUserService.find());
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<User>> findById(@PathVariable String id) {
        ApiResponse<User> response = this.theUserService.findById(id);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @GetMapping("email/{email}")
    public ResponseEntity<ApiResponse<User>> findByEmail(@PathVariable String email) {
        ApiResponse<User> response = this.theUserService.findByEmail(email);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @PostMapping
    public ResponseEntity<ApiResponse<User>> create(@RequestBody User newUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(this.theUserService.create(newUser));
    }

    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<User>> update(@PathVariable String id, @RequestBody User newUser) {
        ApiResponse<User> response = this.theUserService.update(id, newUser);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        ApiResponse<Void> response = this.theUserService.delete(id);
        if (!response.isSuccess()) {
            HttpStatus status = response.getMessage().contains("Doctor o Paciente")
                    ? HttpStatus.CONFLICT
                    : HttpStatus.NOT_FOUND;
            return ResponseEntity.status(status).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("{user_id}/profile/{profile_id}")
    public ResponseEntity<ApiResponse<Void>> addUserProfile(
            @PathVariable String user_id, @PathVariable String profile_id) {
        ApiResponse<Void> response = this.theUserService.addProfile(user_id, profile_id);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @DeleteMapping("{user_id}/profile/{profile_id}")
    public ResponseEntity<ApiResponse<Void>> deleteUserProfile(
            @PathVariable String user_id, @PathVariable String profile_id) {
        ApiResponse<Void> response = this.theUserService.removeProfile(user_id, profile_id);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @PostMapping("{userId}/session/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> addUserSession(
            @PathVariable String userId, @PathVariable String sessionId) {
        ApiResponse<Void> response = this.theUserService.addSession(userId, sessionId);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @DeleteMapping("{userId}/session/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> deleteUserSession(
            @PathVariable String userId, @PathVariable String sessionId) {
        ApiResponse<Void> response = this.theUserService.removeSession(userId, sessionId);
        return response.isSuccess()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }
}