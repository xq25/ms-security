package backend.ms_security.access.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RoleNames;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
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

    static final String SYSTEM_ROLE = "Los roles del sistema no se pueden renombrar ni borrar";

    /**
     * @throws InvalidRequestException (400) si el nombre falta o no cumple la regla de ADR-010 §2
     * @throws ConflictException (409) si ya existe un rol con ese nombre
     */
    public Role create(Role newRole) {
        String name = validName(newRole.getName());
        unique(name, null);
        newRole.setName(name);
        return this.theRoleRepository.save(newRole);
    }

    /**
     * La descripción de un rol del sistema se puede editar; su nombre no.
     *
     * @throws ConflictException (409) si renombra un rol del sistema o el nombre ya existe
     */
    public Role update(String id, Role newRole) {
        Role actualRole = this.theRoleRepository.findById(id).orElse(null);
        if (actualRole == null) throw new NotFoundException("Rol no encontrado");
        String name = validName(newRole.getName());
        if (RoleNames.isSystem(actualRole.getName()) && !name.equals(actualRole.getName())) {
            throw new ConflictException(SYSTEM_ROLE);
        }
        unique(name, id);
        actualRole.setName(name);
        actualRole.setDescription(newRole.getDescription());
        this.theRoleRepository.save(actualRole);
        return actualRole;
    }

    public void delete(String id) {
        Role theRole = this.theRoleRepository.findById(id).orElse(null);
        if (theRole == null) throw new NotFoundException("Rol no encontrado");
        if (RoleNames.isSystem(theRole.getName())) throw new ConflictException(SYSTEM_ROLE);
        List<UserRole> users = this.theUserRoleRepository.findByRoleId(theRole.getId());
        List<RolePermission> permissions = this.theRolePermissionRepository.findByRoleId(theRole.getId());
        if (users != null && !users.isEmpty()) this.theUserRoleRepository.deleteAll(users);
        if (permissions != null && !permissions.isEmpty()) this.theRolePermissionRepository.deleteAll(permissions);
        this.theRoleRepository.delete(theRole);
    }

    private static String validName(String name) {
        if (name == null || name.isBlank()) throw new InvalidRequestException("El nombre del rol es obligatorio");
        return RoleNames.normalize(name).orElseThrow(() -> new InvalidRequestException(
                "El nombre del rol no es válido: minúsculas sin tildes ni espacios, con guiones entre palabras (por ejemplo, catalog-admin)"));
    }

    private void unique(String name, String id) {
        this.theRoleRepository.findByName(name).filter(role -> !role.getId().equals(id)).ifPresent(role -> {
            throw new ConflictException("Ya existe un rol con ese nombre");
        });
    }
}
