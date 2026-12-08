package backend.ms_security.access.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.shared.api.ApiResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RoleService {

    private final RoleRepository theRoleRepository;
    private final UserRoleRepository theUserRoleRepository;
    private final RolePermissionRepository theRolePermissionRepository;

    public RoleService(RoleRepository theRoleRepository,
            UserRoleRepository theUserRoleRepository,
            RolePermissionRepository theRolePermissionRepository) {
        this.theRoleRepository = theRoleRepository;
        this.theUserRoleRepository = theUserRoleRepository;
        this.theRolePermissionRepository = theRolePermissionRepository;
    }

    public ApiResponse<List<Role>> find() {
        return ApiResponse.success(this.theRoleRepository.findAll(), "Roles obtenidos correctamente");
    }

    public ApiResponse<Role> findById(String id) {
        Role role = this.theRoleRepository.findById(id).orElse(null);
        if (role == null) return ApiResponse.error("Rol no encontrado");
        return ApiResponse.success(role, "Rol encontrado");
    }

    public ApiResponse<Role> create(Role newRole) {
        return ApiResponse.success(this.theRoleRepository.save(newRole), "Rol creado correctamente");
    }

    public ApiResponse<Role> update(String id, Role newRole) {
        Role actualRole = this.theRoleRepository.findById(id).orElse(null);
        if (actualRole == null) return ApiResponse.error("Rol no encontrado");
        actualRole.setName(newRole.getName());
        actualRole.setDescription(newRole.getDescription());
        this.theRoleRepository.save(actualRole);
        return ApiResponse.success(actualRole, "Rol actualizado correctamente");
    }

    public ApiResponse<Void> delete(String id) {
        Role theRole = this.theRoleRepository.findById(id).orElse(null);
        if (theRole == null) return ApiResponse.error("Rol no encontrado");
        List<UserRole> users = this.theUserRoleRepository.getUsersByRole(theRole.getId());
        List<RolePermission> permissions = this.theRolePermissionRepository.getPermissionsByRole(theRole.getId());
        if (users != null && !users.isEmpty()) this.theUserRoleRepository.deleteAll(users);
        if (permissions != null && !permissions.isEmpty()) this.theRolePermissionRepository.deleteAll(permissions);
        this.theRoleRepository.delete(theRole);
        return ApiResponse.success("Rol eliminado correctamente");
    }
}