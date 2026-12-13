package backend.ms_security.shared.infrastructure.persistence;

import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import com.mongodb.DBRef;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * R-1 (ADR-023): una lista con referencias cuesta una consulta para los documentos y una por cada referencia,
 * sin importar cuántos documentos haya.
 */
class ReferenceBatchReaderTest {

    private static final ObjectId ADMIN = new ObjectId("69b06a2cb182c24e02435d7c");
    private static final ObjectId PATIENT = new ObjectId("6a0b6a301041bc61dc39cbf5");
    private static final ObjectId P1 = new ObjectId("6a0b6a301041bc61dc39cb01");
    private static final ObjectId P2 = new ObjectId("6a0b6a301041bc61dc39cb02");

    private MongoOperations mongo;
    private ReferenceBatchReader reader;

    @BeforeEach
    void setUp() {
        MappingMongoConverter converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, new MongoMappingContext());
        converter.afterPropertiesSet();
        mongo = mock(MongoOperations.class);
        when(mongo.getConverter()).thenReturn(converter);
        reader = new ReferenceBatchReader(mongo);
    }

    private static Document rolePermission(String id, Object role, Object permission) {
        return new Document("_id", new ObjectId(id)).append("role", role).append("permission", permission);
    }

    private static Permission permission(ObjectId id, String url) {
        Permission p = new Permission();
        p.setId(id.toHexString());
        p.setUrl(url);
        return p;
    }

    @Test
    @DisplayName("arma la lista con una consulta por colección referida, no una por documento")
    void enBloque() {
        when(mongo.find(any(Query.class), eq(Document.class), eq("rolePermission"))).thenReturn(List.of(
                rolePermission("6a0b6a301041bc61dc39cc01", new DBRef("role", ADMIN), new DBRef("permission", P1)),
                rolePermission("6a0b6a301041bc61dc39cc02", new DBRef("role", ADMIN), new DBRef("permission", P2)),
                rolePermission("6a0b6a301041bc61dc39cc03", new DBRef("role", PATIENT), new DBRef("permission", P1))));
        when(mongo.find(any(Query.class), eq(Role.class))).thenReturn(List.of(
                new Role(ADMIN.toHexString(), "admin", ""), new Role(PATIENT.toHexString(), "Patient", "")));
        when(mongo.find(any(Query.class), eq(Permission.class))).thenReturn(List.of(
                permission(P1, "/api/users"), permission(P2, "/api/roles")));

        List<RolePermission> result = reader.find(new Query(), RolePermission.class);

        assertEquals(3, result.size());
        assertEquals("6a0b6a301041bc61dc39cc01", result.get(0).getId());
        assertEquals("admin", result.get(0).getRole().getName());
        assertEquals("/api/users", result.get(0).getPermission().getUrl());
        assertEquals("/api/roles", result.get(1).getPermission().getUrl());
        assertEquals("Patient", result.get(2).getRole().getName());
        assertSame(result.get(0).getRole(), result.get(1).getRole());
        verify(mongo, times(1)).find(any(Query.class), eq(Role.class));
        verify(mongo, times(1)).find(any(Query.class), eq(Permission.class));
    }

    @Test
    @DisplayName("una referencia rota queda en null, igual que con Spring Data")
    void referenciaRota() {
        when(mongo.find(any(Query.class), eq(Document.class), eq("rolePermission"))).thenReturn(List.of(
                rolePermission("6a0b6a301041bc61dc39cc01", new DBRef("role", ADMIN), new DBRef("permission", P1))));
        when(mongo.find(any(Query.class), eq(Role.class))).thenReturn(List.of());
        when(mongo.find(any(Query.class), eq(Permission.class))).thenReturn(List.of(permission(P1, "/api/users")));

        RolePermission result = reader.find(new Query(), RolePermission.class).get(0);

        assertNull(result.getRole());
        assertEquals("/api/users", result.getPermission().getUrl());
    }

    @Test
    @DisplayName("acepta la referencia como documento {$ref, $id} y como campo ausente")
    void referenciaComoDocumento() {
        when(mongo.find(any(Query.class), eq(Document.class), eq("rolePermission"))).thenReturn(List.of(
                rolePermission("6a0b6a301041bc61dc39cc01", new Document("$ref", "role").append("$id", PATIENT), null)));
        when(mongo.find(any(Query.class), eq(Role.class))).thenReturn(List.of(new Role(PATIENT.toHexString(), "Patient", "")));

        RolePermission result = reader.find(new Query(), RolePermission.class).get(0);

        assertEquals("Patient", result.getRole().getName());
        assertNull(result.getPermission());
        verify(mongo, never()).find(any(Query.class), eq(Permission.class));
    }

    @Test
    @DisplayName("una lista vacía no consulta las colecciones referidas")
    void vacia() {
        when(mongo.find(any(Query.class), eq(Document.class), eq("rolePermission"))).thenReturn(List.of());

        assertTrue(reader.find(new Query(), RolePermission.class).isEmpty());
        verify(mongo, never()).find(any(Query.class), eq(Role.class));
    }
}
