package backend.ms_security.user.application.port.out;

/** Pregunta a ms-clasificator si el usuario es doctor o paciente (ADR-007). */
public interface ClinicalRelationChecker {

    boolean hasClinicalRelation(String userId);
}
