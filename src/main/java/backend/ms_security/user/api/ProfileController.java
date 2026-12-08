package backend.ms_security.user.api;

import backend.ms_security.shared.api.ApiResponse;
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
    public ResponseEntity<ApiResponse<List<Profile>>> find() {
        return ResponseEntity.ok(ApiResponse.success(this.theProfileService.find(), "Perfiles obtenidos correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<Profile>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(this.theProfileService.findById(id), "Perfil encontrado"));
    }

    @GetMapping("user/{user_id}")
    public ResponseEntity<ApiResponse<Profile>> findProfileByUser(@PathVariable String user_id) {
        return ResponseEntity.ok(ApiResponse.success(this.theProfileService.findProfileByUser(user_id), "Perfil encontrado"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Profile>> create(@RequestBody Profile newProfile) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(this.theProfileService.create(newProfile), "Perfil creado correctamente"));
    }

    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<Profile>> update(@PathVariable String id, @RequestBody Profile newProfile) {
        return ResponseEntity.ok(ApiResponse.success(this.theProfileService.update(id, newProfile), "Perfil actualizado correctamente"));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.theProfileService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Perfil eliminado correctamente"));
    }
}
