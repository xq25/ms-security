package backend.ms_security.access.api;

import backend.ms_security.access.application.SecurityStats;
import backend.ms_security.access.application.SecurityStatsService;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Resumen para el Panel del administrador de seguridad: solo conteos, ningún dato de usuarios ni sesiones. */
@CrossOrigin
@RestController
@RequestMapping("/api/security-stats")
public class SecurityStatsController {

    private final SecurityStatsService theSecurityStatsService;

    public SecurityStatsController(SecurityStatsService theSecurityStatsService) {
        this.theSecurityStatsService = theSecurityStatsService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<SecurityStats>> get() {
        return ResponseEntity.ok(ApiResponse.success(this.theSecurityStatsService.get(), "Resumen de seguridad obtenido correctamente"));
    }
}
