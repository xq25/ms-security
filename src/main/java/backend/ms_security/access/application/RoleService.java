package backend.ms_security.access.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.shared.domain.exception.NotFoundException;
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

    public List<Role> find() {
        return this.theRoleRepository.findAll();
    }

    public Role findById(String id) {
        Role role = this.theRoleRepository.findById(id).orElse(null);
        if (role == null) throw new NotFoundException("Rol no encontrado");
        return role;
    }

    public Role create(Role newRole) {
        return this.theRoleRepository.save(newRole);
    }

    public Role update(String id, Role newRole) {
        Role actualRole = this.theRoleRepository.findById(id).orElse(null);
        if (actualRole == null) throw new NotFoundException("Rol no encontrado");
        actualRole.setName(newRole.getName());
        actualRole.setDescription(newRole.getDescription());
        this.theRoleRepository.save(actualRole);
        return actualRole;
    }

    public void delete(String id) {
        Role theRole = this.theRoleRepository.findById(id).orElse(null);
        if (theRole == null) throw new NotFoundException("Rol no encontrado");
        List<UserRole> users = this.theUserRoleRepository.getUsersByRole(theRole.getId());
        List<RolePermission> permissions = this.theRolePermissionRepository.getPermissionsByRole(theRole.getId());
        if (users != null && !users.isEmpty()) this.theUserRoleRepository.deleteAll(users);
        if (permissions != null && !permissions.isEmpty()) this.theRolePermissionRepository.deleteAll(permissions);
        this.theRoleRepository.delete(theRole);
    }
}