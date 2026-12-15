package backend.ms_security.auth.domain;

/**
 * Datos del paciente que llegan con el registro público (ADR-016). ms-security no los guarda: los pasa a
 * ms-clasificator, que los valida (documento CC o TI con 6 a 11 dígitos, fecha yyyy-MM-dd no futura, sexo).
 */
public record PatientData(String document, String dob, String sex) {
}
