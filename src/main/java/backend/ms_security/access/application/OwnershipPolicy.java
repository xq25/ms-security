package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.Actor;
import backend.ms_security.access.application.port.out.CurrentActor;
import backend.ms_security.access.domain.RoleNames;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;

/**
 * Pertenencia de usuarios, perfiles y fotos (ADR-008): pasa el dueño (usuario del token) o un administrador.
 * Los servicios responden un recurso ajeno igual que uno inexistente (404, D-6).
 * Sin Actor (fuera de una petición protegida) no pasa nadie.
 */
@Component
public class OwnershipPolicy {

    /** Roles administradores (ADR-008). Los nombres se comparan exactos: ADR-010 los fija en minúsculas. */
    private static final Set<String> ADMIN_ROLES = Set.of(RoleNames.ADMIN, RoleNames.SECURITY_ADMIN);

    private final CurrentActor currentActor;

    public OwnershipPolicy(CurrentActor currentActor) {
        this.currentActor = currentActor;
    }

    /** true si quien pide es el dueño del recurso o un administrador. */
    public boolean allows(String ownerId) {
        return this.currentActor.get()
                .map(actor -> isAdmin(actor) || (ownerId != null && ownerId.equals(actor.userId())))
                .orElse(false);
    }

    /** true si quien pide tiene un rol administrador. */
    public boolean isAdmin() {
        return this.currentActor.get().map(OwnershipPolicy::isAdmin).orElse(false);
    }

    /** Quién hace la petición, con su sesión y alcance. */
    public Optional<Actor> actor() {
        return this.currentActor.get();
    }

    /** Id del usuario que hace la petición. */
    public Optional<String> actorId() {
        return this.currentActor.get().map(Actor::userId);
    }

    private static boolean isAdmin(Actor actor) {
        return actor.roleNames().stream().anyMatch(ADMIN_ROLES::contains);
    }
}
