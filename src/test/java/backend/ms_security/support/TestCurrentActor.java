package backend.ms_security.support;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.access.application.port.out.Actor;
import backend.ms_security.access.application.port.out.CurrentActor;

import java.util.List;
import java.util.Optional;

/**
 * Actor de la petición para pruebas, sin servidor ni interceptor (ADR-008).
 * Empieza como administrador para que las pruebas que no tratan de pertenencia conserven su comportamiento.
 */
public final class TestCurrentActor implements CurrentActor {

    public static final String ADMIN_ID = "admin-id";

    private Actor actor = new Actor(ADMIN_ID, List.of("admin"));

    public static TestCurrentActor admin() {
        return new TestCurrentActor();
    }

    /** Política real sobre este actor. */
    public OwnershipPolicy policy() {
        return new OwnershipPolicy(this);
    }

    public TestCurrentActor as(String userId, String... roleNames) {
        this.actor = new Actor(userId, List.of(roleNames));
        return this;
    }

    public TestCurrentActor none() {
        this.actor = null;
        return this;
    }

    @Override
    public Optional<Actor> get() {
        return Optional.ofNullable(this.actor);
    }
}
