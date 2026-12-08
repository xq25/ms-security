package backend.ms_security.auth.api.dto;

import backend.ms_security.user.domain.User;
import lombok.Data;

@Data
public class RegisterRequest {
    private User user;
    private String defaultRoleId;
}
