package backend.ms_security.integration.api;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.integration.application.InternalService;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.support.LogCapture;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato de las rutas getway/security/api/** que usa ms-clasificator (plan, 7.1; ADR-005, punto 3).
 * Deben pasar sin cambios en todas las fases del refactor, salvo las marcadas BUG CONOCIDO.
 */
class InternalControllerContractTest {

    private static final String BASE = "/getway/security/api/";
    private static final String SECRET = "secreto-de-prueba";
    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String PASSWORD_HASH = "hash-de-la-clave";

    private InternalService gatewayService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        gatewayService = mock(InternalService.class);
        mockMvc = mockMvcWithSecret(SECRET);
    }

    /** Como en la aplicación: el GlobalExceptionHandler traduce los errores de dominio. */
    private MockMvc mockMvcWithSecret(String secret) {
        return MockMvcBuilders.standaloneSetup(new InternalController(gatewayService, secret))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Nested
    @DisplayName("GET {userId}/exist")
    class Exist {

        @Test
        @DisplayName("con secretKey válida responde 200 y data=true si el usuario existe")
        void existe() throws Exception {
            when(gatewayService.existUserById(USER_ID)).thenReturn(true);

            mockMvc.perform(get(BASE + USER_ID + "/exist").header("secretKey", SECRET))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").value(true))
                    .andExpect(jsonPath("$.message").value("Validación completada"));
        }

        @Test
        @DisplayName("si el usuario no existe responde 200 con data=false (no 404)")
        void noExiste() throws Exception {
            when(gatewayService.existUserById(USER_ID)).thenReturn(false);

            mockMvc.perform(get(BASE + USER_ID + "/exist").header("secretKey", SECRET))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").value(false));
        }

        @Test
        @DisplayName("con secretKey inválida responde 401 con ApiResponse de error")
        void secretInvalida() throws Exception {
            mockMvc.perform(get(BASE + USER_ID + "/exist").header("secretKey", "otra"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Invalid secret key"));
            verifyNoInteractions(gatewayService);
        }

        @Test
        @DisplayName("sin secretKey responde 401")
        void sinSecret() throws Exception {
            mockMvc.perform(get(BASE + USER_ID + "/exist"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(gatewayService);
        }
    }

    @Nested
    @DisplayName("POST {userId}/assign-role/{roleKey}")
    class AssignRole {

        private UserRole userRole() {
            return new UserRole(new User(USER_ID, "Doctor", "d@test.local", PASSWORD_HASH), new Role("r-doctor", "Doctor", ""));
        }

        @Test
        @DisplayName("asigna el rol y responde 200 con el UserRole")
        void asigna() throws Exception {
            when(gatewayService.assignDefaultRole(USER_ID, "doctor"))
                    .thenReturn(userRole());

            mockMvc.perform(post(BASE + USER_ID + "/assign-role/doctor").header("secretKey", SECRET))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.message").value("Rol asignado al usuario correctamente"));
        }

        @Test
        @DisplayName("S-8: no registra la respuesta (incluiría el hash de la contraseña)")
        void noRegistraElHash() throws Exception {
            when(gatewayService.assignDefaultRole(USER_ID, "doctor"))
                    .thenReturn(userRole());

            try (LogCapture logs = LogCapture.of(InternalController.class)) {
                mockMvc.perform(post(BASE + USER_ID + "/assign-role/doctor").header("secretKey", SECRET))
                        .andExpect(status().isOk());

                assertFalse(logs.text().isEmpty(), "debe registrar algo para que la prueba tenga sentido");
                assertFalse(logs.text().contains(PASSWORD_HASH), logs.text());
            }
        }

        @Test
        @DisplayName("si el servicio falla responde 400 con el mensaje del servicio")
        void falla() throws Exception {
            when(gatewayService.assignDefaultRole(USER_ID, "admin"))
                    .thenThrow(new InvalidRequestException("Rol no permitido"));

            mockMvc.perform(post(BASE + USER_ID + "/assign-role/admin").header("secretKey", SECRET))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Rol no permitido"));
        }

        @Test
        @DisplayName("S-14 corregido: sin secretKey responde 401 y no asigna el rol")
        void sinSecretResponde401() throws Exception {
            mockMvc.perform(post(BASE + USER_ID + "/assign-role/doctor"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.message").value("Invalid secret key"));
            verifyNoInteractions(gatewayService);
        }

        @Test
        @DisplayName("S-14 corregido: con secretKey inválida responde 401 y no asigna el rol")
        void secretInvalidaResponde401() throws Exception {
            mockMvc.perform(post(BASE + USER_ID + "/assign-role/doctor").header("secretKey", "otra"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid secret key"));
            verifyNoInteractions(gatewayService);
        }

        @Test
        @DisplayName("S-10: una secretKey que solo comparte el prefijo, o de otra longitud, no pasa")
        void prefijoNoPasa() throws Exception {
            mockMvc.perform(post(BASE + USER_ID + "/assign-role/doctor").header("secretKey", SECRET.substring(0, 5)))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post(BASE + USER_ID + "/assign-role/doctor").header("secretKey", SECRET + "x"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(gatewayService);
        }

        @Test
        @DisplayName("S-10: si ms.secret.key falta o está vacía, el servicio no arranca y dice qué variable configurar")
        void sinSecretConfigurada() {
            for (String secret : new String[] {null, "", "   "}) {
                IllegalStateException e = assertThrows(IllegalStateException.class,
                        () -> new InternalController(gatewayService, secret));
                assertTrue(e.getMessage().contains("MS_SECRET_KEY"), e.getMessage());
            }
        }
    }

    @Nested
    @DisplayName("GET get-name/{userId}")
    class GetName {

        @Test
        @DisplayName("responde 200 con el nombre como texto plano (no ApiResponse)")
        void nombre() throws Exception {
            when(gatewayService.getUserNameById(USER_ID)).thenReturn("Ana Pérez");

            mockMvc.perform(get(BASE + "get-name/" + USER_ID).header("secretKey", SECRET))
                    .andExpect(status().isOk())
                    .andExpect(content().string("Ana Pérez"));
        }

        @Test
        @DisplayName("si el usuario no existe responde 404 sin cuerpo")
        void noExiste() throws Exception {
            when(gatewayService.getUserNameById(USER_ID)).thenReturn(null);

            mockMvc.perform(get(BASE + "get-name/" + USER_ID).header("secretKey", SECRET))
                    .andExpect(status().isNotFound())
                    .andExpect(content().string(""));
        }

        @Test
        @DisplayName("con secretKey inválida responde 401 sin cuerpo")
        void secretInvalida() throws Exception {
            mockMvc.perform(get(BASE + "get-name/" + USER_ID).header("secretKey", "otra"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().string(""));
            verifyNoInteractions(gatewayService);
        }
    }

    @Nested
    @DisplayName("GET get-email/{userId}")
    class GetEmail {

        @Test
        @DisplayName("responde 200 con el correo como texto plano (no ApiResponse)")
        void correo() throws Exception {
            when(gatewayService.getUserEmailById(USER_ID)).thenReturn("ana@test.local");

            mockMvc.perform(get(BASE + "get-email/" + USER_ID).header("secretKey", SECRET))
                    .andExpect(status().isOk())
                    .andExpect(content().string("ana@test.local"));
        }

        @Test
        @DisplayName("si el usuario no existe responde 404 sin cuerpo")
        void noExiste() throws Exception {
            when(gatewayService.getUserEmailById(USER_ID)).thenReturn(null);

            mockMvc.perform(get(BASE + "get-email/" + USER_ID).header("secretKey", SECRET))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("con secretKey inválida responde 401")
        void secretInvalida() throws Exception {
            mockMvc.perform(get(BASE + "get-email/" + USER_ID).header("secretKey", "otra"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(gatewayService);
        }
    }
}
