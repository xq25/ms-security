package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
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
        Permission existing = this.thePermissionRepository.findByUrlAndMethod(newPermission.getUrl(), newPermission.getMethodValue()).orElse(null);
        if (existing != null) throw new ConflictException("El permiso con esas características ya existe");
        return this.thePermissionRepository.save(newPermission);
    }

    public Permission update(String id, Permission newPermission) {
        Permission actual = this.thePermissionRepository.findById(id).orElse(null);
        if (actual == null) throw new NotFoundException("Permiso no encontrado");
        actual.setUrl(newPermission.getUrl());
        actual.setMethod(newPermission.getMethod());
        actual.setModel(newPermission.getModel());
        this.thePermissionRepository.save(actual);
        return actual;
    }

    public void delete(String id) {
        Permission thePermission = this.thePermissionRepository.findById(id).orElse(null);
        if (thePermission == null) throw new NotFoundException("Permiso no encontrado");
        List<RolePermission> roles = this.theRolePermissionRepository.findByPermissionId(thePermission.getId());
        if (roles != null && !roles.isEmpty()) this.theRolePermissionRepository.deleteAll(roles);
        this.thePermissionRepository.delete(thePermission);
    }
}