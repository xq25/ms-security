package backend.ms_security.auth.api.dto;

import backend.ms_security.user.domain.User;
import backend.ms_security.auth.domain.PatientData;
import lombok.Data;

@Data
public class RegisterRequest {
    private User user;
    // ADR-016: el registro público crea también el paciente en ms-clasificator
    private PatientData patient;
    private String defaultRoleId;
}
