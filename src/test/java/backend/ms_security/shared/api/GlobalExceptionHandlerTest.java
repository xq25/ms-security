package backend.ms_security.shared.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ResponseBody;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D-10: errores inesperados con ApiResponse; los de Spring conservan su código. */
class GlobalExceptionHandlerTest {

    // @Controller y no @RestController: PermisosJsonTest recorre los @RestController reales
    @Controller
    @ResponseBody
    static class Falla {
        @GetMapping("/falla")
        ResponseEntity<String> falla() {
            throw new IllegalStateException("detalle interno: mongodb://usuario@host");
        }

        @GetMapping("/numero/{n}")
        ResponseEntity<String> numero(@PathVariable Integer n) {
            return ResponseEntity.ok("ok");
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new Falla()).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("un error inesperado responde 500 con ApiResponse y un mensaje genérico, sin el detalle interno")
    void inesperado() throws Exception {
        mockMvc.perform(get("/falla"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Ocurrió un error inesperado. Intenta de nuevo más tarde."));
    }

    @Test
    @DisplayName("los errores de Spring conservan su código: método no permitido 405 y parámetro inválido 400")
    void erroresDeSpring() throws Exception {
        mockMvc.perform(post("/falla")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/numero/abc")).andExpect(status().isBadRequest());
    }
}
