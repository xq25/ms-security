package backend.ms_security.auth.api;

import backend.ms_security.auth.application.SessionService;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService theSessionService;

    public SessionController(SessionService theSessionService) {
        this.theSessionService = theSessionService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<Session>>> find() {
        return ResponseEntity.ok(ApiResponse.success(this.theSessionService.find(), "Sesiones obtenidas correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<Session>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(this.theSessionService.findById(id), "Sesión encontrada"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Session>> create(@RequestBody Session newSession) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(this.theSessionService.create(newSession), "Sesión creada correctamente"));
    }

    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<Session>> update(@PathVariable String id, @RequestBody Session newSession) {
        return ResponseEntity.ok(ApiResponse.success(this.theSessionService.update(id, newSession), "Sesión actualizada correctamente"));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.theSessionService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Sesión eliminada correctamente"));
    }
}
