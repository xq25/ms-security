package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.RoutePattern;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PermissionService {

    private final PermissionRepository thePermissionRepository;
    private final RolePermissionRepository theRolePermissionRepository;

    public PermissionService(PermissionRepository thePermissionRepository,
            RolePermissionRepository theRolePermissionRepository) {
        this.thePermissionRepository = thePermissionRepository;
        this.theRolePermissionRepository = theRolePermissionRepository;
    }

    public List<Permission> find() {
        return this.thePermissionRepository.findAll();
    }

    public Permission findById(String id) {
        Permission p = this.thePermissionRepository.findById(id).orElse(null);
        if (p == null) throw new NotFoundException("Permiso no encontrado");
        return p;
    }

    public Permission create(Permission newPermission) {
        if (newPermission == null) throw new InvalidRequestException("Faltan los datos del permiso");
        newPermission.setUrl(this.validPattern(newPermission));
        this.unique(newPermission, null);
        return this.thePermissionRepository.save(newPermission);
    }

    public Permission update(String id, Permission newPermission) {
        Permission actual = this.thePermissionRepository.findById(id).orElse(null);
        if (actual == null) throw new NotFoundException("Permiso no encontrado");
        if (newPermission == null) throw new InvalidRequestException("Faltan los datos del permiso");
        newPermission.setUrl(this.validPattern(newPermission));
        this.unique(newPermission, id);
        actual.setUrl(newPermission.getUrl());
        actual.setMethod(newPermission.getMethod());
        actual.setModel(newPermission.getModel());
        this.thePermissionRepository.save(actual);
        return actual;
    }

    /**
     * ADR-013: la ruta se guarda como patrón, con cada hueco escrito {@code {id}}; la pantalla de permisos del front
     * puede seguir escribiendo {@code ?}. Una ruta mal escrita o sin método responde 400.
     */
    private String validPattern(Permission permission) {
        if (permission.getMethod() == null) throw new InvalidRequestException("El método del permiso es obligatorio");
        if (permission.getUrl() == null || permission.getUrl().isBlank()) {
            throw new InvalidRequestException("La ruta del permiso es obligatoria");
        }
        return RoutePattern.normalize(permission.getUrl()).orElseThrow(() -> new InvalidRequestException(
                "La ruta del permiso no es válida: debe empezar con /, sin tramos vacíos, y cada hueco ({id} o ?) al final de su tramo"));
    }

    // Mismo método y misma ruta, comparadas ya normalizadas: /api/users/? y /api/users/{id} son el mismo permiso.
    private void unique(Permission permission, String ownId) {
        boolean taken = this.thePermissionRepository.findByMethod(permission.getMethodValue()).stream()
                .filter(p -> !p.getId().equals(ownId))
                .anyMatch(p -> RoutePattern.normalize(p.getUrl()).map(permission.getUrl()::equals).orElse(false));
        if (taken) throw new ConflictException("El permiso con esas características ya existe");
    }

    public void delete(String id) {
        Permission thePermission = this.thePermissionRepository.findById(id).orElse(null);
        if (thePermission == null) throw new NotFoundException("Permiso no encontrado");
        List<RolePermission> roles = this.theRolePermissionRepository.findByPermissionId(thePermission.getId());
        if (roles != null && !roles.isEmpty()) this.theRolePermissionRepository.deleteAll(roles);
        this.thePermissionRepository.delete(thePermission);
    }
}