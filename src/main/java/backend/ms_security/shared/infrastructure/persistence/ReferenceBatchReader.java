package backend.ms_security.shared.infrastructure.persistence;

import com.mongodb.DBRef;
import org.bson.Document;
import org.springframework.data.mapping.Association;
import org.springframework.data.mapping.PersistentPropertyAccessor;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.data.mongodb.core.mapping.MongoPersistentEntity;
import org.springframework.data.mongodb.core.mapping.MongoPersistentProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lee listas de documentos con {@code @DBRef} en bloque (R-1, ADR-023). Spring Data resuelve cada referencia con
 * una consulta aparte, documento por documento: una lista de N elementos con dos referencias cuesta 1 + 2N
 * consultas. Aquí se leen los documentos sin resolverlas, se juntan los ids y cada colección referida se trae con
 * una sola consulta {@code $in}: 1 + una por referencia, sin importar N.
 * <p>
 * Una referencia rota (el documento ya no existe) queda en {@code null}, igual que con Spring Data.
 */
@Component
public class ReferenceBatchReader {

    private final MongoOperations mongo;

    public ReferenceBatchReader(MongoOperations mongo) {
        this.mongo = mongo;
    }

    public <T> List<T> find(Query query, Class<T> type) {
        MongoConverter converter = this.mongo.getConverter();
        MongoPersistentEntity<?> entity = converter.getMappingContext().getRequiredPersistentEntity(type);
        List<Document> docs = this.mongo.find(query, Document.class, entity.getCollection());

        List<MongoPersistentProperty> refs = new ArrayList<>();
        // Spring Data trata los @DBRef como asociaciones: doWithProperties no los recorre.
        entity.doWithAssociations((Association<MongoPersistentProperty> association) -> {
            if (association.getInverse().isDbReference()) refs.add(association.getInverse());
        });
        Map<String, Map<String, Object>> loaded = new HashMap<>();
        for (MongoPersistentProperty ref : refs) {
            loaded.put(ref.getFieldName(), this.load(docs, ref, converter));
        }

        List<T> result = new ArrayList<>(docs.size());
        for (Document doc : docs) {
            Document plain = new Document(doc);
            refs.forEach(ref -> plain.remove(ref.getFieldName()));
            PersistentPropertyAccessor<T> accessor = entity.getPropertyAccessor(converter.read(type, plain));
            for (MongoPersistentProperty ref : refs) {
                Object id = refId(doc.get(ref.getFieldName()));
                if (id != null) accessor.setProperty(ref, loaded.get(ref.getFieldName()).get(String.valueOf(id)));
            }
            result.add(accessor.getBean());
        }
        return result;
    }

    // Todos los documentos referidos por esta propiedad, con una sola consulta, por id.
    private Map<String, Object> load(List<Document> docs, MongoPersistentProperty ref, MongoConverter converter) {
        Set<Object> ids = new LinkedHashSet<>();
        for (Document doc : docs) {
            Object id = refId(doc.get(ref.getFieldName()));
            if (id != null) ids.add(id);
        }
        if (ids.isEmpty()) return Map.of();
        Class<?> refType = ref.getActualType();
        MongoPersistentEntity<?> refEntity = converter.getMappingContext().getRequiredPersistentEntity(refType);
        Map<String, Object> byId = new HashMap<>();
        for (Object item : this.mongo.find(new Query(Criteria.where("_id").in(ids)), refType)) {
            byId.put(String.valueOf(refEntity.getIdentifierAccessor(item).getIdentifier()), item);
        }
        return byId;
    }

    // El id de una referencia guardada: DBRef, o {$ref, $id} si el driver lo entrega como documento.
    static Object refId(Object value) {
        if (value instanceof DBRef ref) return ref.getId();
        if (value instanceof Document doc) return doc.get("$id");
        return null;
    }
}
