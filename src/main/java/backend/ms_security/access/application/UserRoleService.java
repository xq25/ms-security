package backend.ms_security.access.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.infrastructure.persistence.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserRoleService {

    private final UserRoleRepository theUserRoleRepository;
    private final RoleRepository theRoleRepository;
    private final UserRepository theUserRepository;

    public UserRoleService(UserRoleRepository theUserRoleRepository,
            RoleRepository theRoleRepository,
            UserRepository theUserRepository) {
        this.theUserRoleRepository = theUserRoleRepository;
        this.theRoleRepository = theRoleRepository;
        this.theUserRepository = theUserRepository;
    }

    public List<UserRole> getRolesByUser(String user_id) {
        User theUser = this.theUserRepository.findById(user_id).orElse(null);
        if (theUser == null) throw new NotFoundException("Usuario no encontrado");
        return this.theUserRoleRepository.getRolesByUser(user_id);
    }

    public List<UserRole> getUsersByRole(String role_id) {
        Role theRole = this.theRoleRepository.findById(role_id).orElse(null);
        if (theRole == null) throw new NotFoundException("Rol no encontrado");
        return this.theUserRoleRepository.getUsersByRole(role_id);
    }

    public UserRole addUserRole(String userId, String roleId) {
        User user = this.theUserRepository.findById(userId).orElse(null);
        if(user == null){
            throw new NotFoundException("Usuario no encontrado con ID: " + userId);
        }

        Role role = this.theRoleRepository.findById(roleId).orElse(null);
        if(role == null){
            throw new NotFoundException("Rol no encontrado con ID: " + roleId);
        }

        UserRole sameUserRole = this.theUserRoleRepository.getByUserIdAndRoleId(userId, roleId);
        if(sameUserRole != null){
            // BUG CONOCIDO B-4: es un conflicto (409), pero hoy responde 404. Se mantiene hasta decidir el cambio.
            throw new NotFoundException("El usuario ya tiene asignado este rol");
        }

        UserRole newUserRole = this.theUserRoleRepository.save(new UserRole(user, role));
        return newUserRole;

    }

    public void removeUserRole(String userRoleId) {
        UserRole userRole = this.theUserRoleRepository.findById(userRoleId).orElse(null);
        if (userRole == null) throw new NotFoundException("Relación usuario-rol no encontrada");
        this.theUserRoleRepository.delete(userRole);
    }
}