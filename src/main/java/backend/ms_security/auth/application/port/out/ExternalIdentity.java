package backend.ms_security.auth.application.port.out;

/** Identidad que confirma un proveedor externo (Google, GitHub, Microsoft). */
public record ExternalIdentity(String email, String name) {
}
