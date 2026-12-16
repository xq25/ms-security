package backend.ms_security.auth.infrastructure.persistence;

import backend.ms_security.auth.domain.Session;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Qué cuenta como sesión abierta en el resumen de seguridad (ADR-014). */
class SessionPersistenceAdapterTest {

    @Test
    @DisplayName("abierta = activa, sin vencer y no es de recuperar contraseña")
    void criterioDeSesionAbierta() {
        Date now = new Date();

        Document query = SessionPersistenceAdapter.openAt(now).getQueryObject();

        assertEquals(true, query.get("active"));
        assertEquals(new Document("$gt", now), query.get("expiration"));
        assertEquals(new Document("$ne", Session.PASSWORD_RESET_SCOPE), query.get("scope"));
    }
}
