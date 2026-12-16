package backend.ms_security.auth.api.dto;

import backend.ms_security.auth.domain.PatientData;

/**
 * Cuerpo de register/oauth/{proveedor} (ADR-027): el token del proveedor, que se verifica otra vez, y los datos de
 * paciente con el mismo formato que el registro público (ADR-016).
 */
public record OAuthRegisterRequest(String idToken, String document, String dob, String sex) {

    public PatientData patient() {
        return new PatientData(this.document, this.dob, this.sex);
    }
}
