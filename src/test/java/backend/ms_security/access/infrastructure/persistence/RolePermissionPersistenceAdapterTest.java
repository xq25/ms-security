package backend.ms_security.access.infrastructure.persistence;

import backend.ms_security.shared.infrastructure.persistence.ReferenceBatchReader;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** R-1 (ADR-023): el permiso de todos los roles del usuario se comprueba con una sola consulta de existencia. */
class RolePermissionPersistenceAdapterTest {

    private static final String ADMIN = "69b06a2cb182c24e02435d7c";
    private static final String PATIENT = "6a0b6a301041bc61dc39cbf5";
    private static final String PERMISSION = "6a0b6a301041bc61dc39cb01";

    private final MongoOperations mongo = mock(MongoOperations.class);
    private final RolePermissionPersistenceAdapter adapter = new RolePermissionPersistenceAdapter(
            mock(RolePermissionMongoRepository.class), mock(ReferenceBatchReader.class), mongo);

    @Test
    @DisplayName("una consulta con $in de los roles y de los permisos que coinciden")
    void unaConsulta() {
        when(mongo.exists(any(Query.class), eq("rolePermission"))).thenReturn(true);

        assertTrue(adapter.existsByRoleIdsAndPermissionIds(List.of(ADMIN, PATIENT), List.of(PERMISSION)));

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongo, times(1)).exists(query.capture(), eq("rolePermission"));
        Document filter = query.getValue().getQueryObject();
        assertEquals(List.of(new ObjectId(ADMIN), new ObjectId(PATIENT)), ((Document) filter.get("role.$id")).get("$in"));
        assertEquals(List.of(new ObjectId(PERMISSION)), ((Document) filter.get("permission.$id")).get("$in"));
    }

    @Test
    @DisplayName("sin roles o con ids inválidos responde false sin consultar")
    void sinRoles() {
        assertFalse(adapter.existsByRoleIdsAndPermissionIds(List.of(), List.of(PERMISSION)));
        assertFalse(adapter.existsByRoleIdsAndPermissionIds(List.of("x"), List.of(PERMISSION)));
        assertFalse(adapter.existsByRoleIdsAndPermissionIds(List.of(ADMIN), List.of("x")));
        assertFalse(adapter.existsByRoleIdsAndPermissionIds(List.of(ADMIN), null));
        verifyNoInteractions(mongo);
    }
}
