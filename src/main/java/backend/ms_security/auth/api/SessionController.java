package backend.ms_security.auth.api;

import backend.ms_security.auth.api.dto.SessionSummary;
import backend.ms_security.auth.application.SessionService;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado) los lanza el servicio y los traduce GlobalExceptionHandler.
// ADR-015, S-9: las sesiones se listan sin token ni código 2FA, y no se crean ni se editan por aquí: solo nacen del
// login, el registro y la recuperación de contraseña.
@CrossOrigin
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService theSessionService;

    public SessionController(SessionService theSessionService) {
        this.theSessionService = theSessionService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<SessionSummary>>> find() {
        List<SessionSummary> sessions = this.theSessionService.find().stream().map(SessionSummary::from).toList();
        return ResponseEntity.ok(ApiResponse.success(sessions, "Sesiones obtenidas correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<SessionSummary>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(SessionSummary.from(this.theSessionService.findById(id)), "Sesión encontrada"));
    }


    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.theSessionService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Sesión eliminada correctamente"));
    }
}
