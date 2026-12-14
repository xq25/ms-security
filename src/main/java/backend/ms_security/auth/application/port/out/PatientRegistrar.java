package backend.ms_security.auth.application.port.out;

import backend.ms_security.auth.domain.PatientData;

/** Crea en ms-clasificator el paciente de un usuario recién registrado, por el canal interno (ADR-016, ADR-007). */
public interface PatientRegistrar {

    /**
     * @throws backend.ms_security.shared.domain.exception.InvalidRequestException (400) si ms-clasificator rechaza los
     *         datos, con su motivo (documento repetido o con formato inválido, fecha futura…)
     * @throws backend.ms_security.shared.domain.exception.ExternalServiceException (503) si no responde
     */
    void register(String userId, PatientData patient);
}
