package backend.ms_security.access.application;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.infrastructure.persistence.PermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.shared.domain.exception.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RolePermissionService {

    private final RolePermissionRepository theRolePermissionRepository;
    private final RoleRepository theRoleRepository;
    private final PermissionRepository thePermissionRepository;

    public RolePermissionService(RolePermissionRepository theRolePermissionRepository,
            RoleRepository theRoleRepository,
            PermissionRepository thePermissionRepository) {
        this.theRolePermissionRepository = theRolePermissionRepository;
        this.theRoleRepository = theRoleRepository;
        this.thePermissionRepository = thePermissionRepository;
    }

    public List<RolePermission> getPermissionsByRole(String role_id) {
        return this.theRolePermissionRepository.getPermissionsByRole(role_id);
    }

    public List<RolePermission> getRolesByPermission(String permission_id) {
        return this.theRolePermissionRepository.getRolesByPermission(permission_id);
    }

    public RolePermission addRolePermission(String role_id, String permission_id) {
        Role role = this.theRoleRepository.findById(role_id).orElse(null);
        Permission permission = this.thePermissionRepository.findById(permission_id).orElse(null);
        if (role == null || permission == null) throw new NotFoundException("Rol o permiso no encontrado");
        RolePermission newRolePermission = this.theRolePermissionRepository.save(new RolePermission(role, permission));
        return newRolePermission;
    }

    public void removeRolePermission(String role_permission_id) {
        RolePermission rp = this.theRolePermissionRepository.findById(role_permission_id).orElse(null);
        if (rp == null) throw new NotFoundException("Relación rol-permiso no encontrada");
        this.theRolePermissionRepository.delete(rp);
    }
}