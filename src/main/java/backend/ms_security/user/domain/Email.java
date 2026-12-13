package backend.ms_security.user.domain;

import java.util.Locale;

/**
 * Forma única del correo de un usuario (ADR-018, B-6): sin espacios alrededor y en minúsculas.
 * Se aplica al guardar y al buscar, así "Ana@Test.local " y "ana@test.local" son el mismo usuario.
 */
public final class Email {

    private Email() {
    }

    /** @return el correo normalizado, o {@code null} si llega {@code null} */
    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
