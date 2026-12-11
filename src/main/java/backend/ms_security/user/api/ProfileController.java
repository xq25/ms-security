package backend.ms_security.user.api;

import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.api.dto.ProfileResponse;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.domain.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/profiles")
public class ProfileController {

    private final ProfileService theProfileService;

    public ProfileController(ProfileService theProfileService) {
        this.theProfileService = theProfileService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<ProfileResponse>>> find() {
        List<ProfileResponse> profiles = this.theProfileService.find().stream().map(ProfileResponse::from).toList();
        return ResponseEntity.ok(ApiResponse.success(profiles, "Perfiles obtenidos correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<ProfileResponse>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(this.theProfileService.findById(id)), "Perfil encontrado"));
    }

    @GetMapping("user/{user_id}")
    public ResponseEntity<ApiResponse<ProfileResponse>> findProfileByUser(@PathVariable String user_id) {
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(this.theProfileService.findProfileByUser(user_id)), "Perfil encontrado"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProfileResponse>> create(@RequestBody Profile newProfile) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(ProfileResponse.from(this.theProfileService.create(newProfile)), "Perfil creado correctamente"));
    }

    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<ProfileResponse>> update(@PathVariable String id, @RequestBody Profile newProfile) {
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(this.theProfileService.update(id, newProfile)), "Perfil actualizado correctamente"));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.theProfileService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Perfil eliminado correctamente"));
    }
}
