package backend.ms_security.access.api;

import backend.ms_security.access.application.PermissionService;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/permissions")
public class PermissionController {

    private final PermissionService thePermissionService;

    public PermissionController(PermissionService thePermissionService) {
        this.thePermissionService = thePermissionService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<Permission>>> find() {
        return ResponseEntity.ok(ApiResponse.success(this.thePermissionService.find(), "Permisos obtenidos correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<Permission>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(this.thePermissionService.findById(id), "Permiso encontrado"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Permission>> create(@RequestBody Permission newPermission) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(this.thePermissionService.create(newPermission), "Permiso creado correctamente"));
    }

    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<Permission>> update(@PathVariable String id, @RequestBody Permission newPermission) {
        return ResponseEntity.ok(ApiResponse.success(this.thePermissionService.update(id, newPermission), "Permiso actualizado correctamente"));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.thePermissionService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Permiso eliminado correctamente"));
    }
}
