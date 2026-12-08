package backend.ms_security.access.api;

import backend.ms_security.access.application.RoleService;
import backend.ms_security.access.domain.Role;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Los errores (no encontrado, conflicto) los lanza el servicio y los traduce GlobalExceptionHandler.
@CrossOrigin
@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService theRoleService;

    public RoleController(RoleService theRoleService) {
        this.theRoleService = theRoleService;
    }

    @GetMapping("")
    public ResponseEntity<ApiResponse<List<Role>>> find() {
        return ResponseEntity.ok(ApiResponse.success(this.theRoleService.find(), "Roles obtenidos correctamente"));
    }

    @GetMapping("{id}")
    public ResponseEntity<ApiResponse<Role>> findById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(this.theRoleService.findById(id), "Rol encontrado"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Role>> create(@RequestBody Role newRole) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(this.theRoleService.create(newRole), "Rol creado correctamente"));
    }

    @PutMapping("{id}")
    public ResponseEntity<ApiResponse<Role>> update(@PathVariable String id, @RequestBody Role newRole) {
        return ResponseEntity.ok(ApiResponse.success(this.theRoleService.update(id, newRole), "Rol actualizado correctamente"));
    }

    @DeleteMapping("{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        this.theRoleService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Rol eliminado correctamente"));
    }
}
