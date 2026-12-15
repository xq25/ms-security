package backend.ms_security.access.api;

import backend.ms_security.access.application.RoleService;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Caracterización HTTP de /api/roles (fase 2, ADR-005): controlador y servicio reales, repositorios simulados.
 * Fija código, success y message de cada ruta para que el cambio a excepciones no los altere.
 */
class RoleControllerTest {

    private RoleRepository roleRepository;
    private MockMvc mockMvc;
    private final Role role = new Role("r-1", "doctor", "Médicos");

    @BeforeEach
    void setUp() {
        roleRepository = mock(RoleRepository.class);
        when(roleRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        RoleService service = new RoleService(roleRepository, mock(UserRoleRepository.class), mock(RolePermissionRepository.class));
        mockMvc = MockMvcBuilders.standaloneSetup(new RoleController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("GET /api/roles → 200")
    void listar() throws Exception {
        when(roleRepository.findAll()).thenReturn(List.of(role));
        mockMvc.perform(get("/api/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Roles obtenidos correctamente"))
                .andExpect(jsonPath("$.data[0].name").value("doctor"));
    }

    @Test
    @DisplayName("GET /api/roles/{id} → 200 si existe")
    void buscarExiste() throws Exception {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        mockMvc.perform(get("/api/roles/r-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Rol encontrado"))
                .andExpect(jsonPath("$.data.id").value("r-1"));
    }

    @Test
    @DisplayName("GET /api/roles/{id} → 404 si no existe")
    void buscarNoExiste() throws Exception {
        mockMvc.perform(get("/api/roles/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Rol no encontrado"))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("POST /api/roles → 201")
    void crear() throws Exception {
        mockMvc.perform(post("/api/roles").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"doctor\",\"description\":\"Médicos\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Rol creado correctamente"))
                .andExpect(jsonPath("$.data.name").value("doctor"));
    }

    @Test
    @DisplayName("PUT /api/roles/{id} → 200 si existe")
    void actualizar() throws Exception {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(new Role("r-1", "viejo", "")));
        mockMvc.perform(put("/api/roles/r-1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"nuevo\",\"description\":\"d\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Rol actualizado correctamente"))
                .andExpect(jsonPath("$.data.name").value("nuevo"));
    }

    @Test
    @DisplayName("PUT /api/roles/{id} → 404 si no existe")
    void actualizarNoExiste() throws Exception {
        mockMvc.perform(put("/api/roles/x").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"n\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Rol no encontrado"));
    }

    @Test
    @DisplayName("DELETE /api/roles/{id} → 200 sin data (rol propio)")
    void borrar() throws Exception {
        Role auditor = new Role("r-2", "auditor", "");
        when(roleRepository.findById("r-2")).thenReturn(Optional.of(auditor));
        mockMvc.perform(delete("/api/roles/r-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Rol eliminado correctamente"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(roleRepository).delete(auditor);
    }

    @Test
    @DisplayName("S-15: DELETE de un rol del sistema → 409")
    void borrarRolDelSistema() throws Exception {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        mockMvc.perform(delete("/api/roles/r-1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Los roles del sistema no se pueden renombrar ni borrar"));
        verify(roleRepository, never()).delete(any());
    }

    @Test
    @DisplayName("POST /api/roles con espacios → 400")
    void crearNombreInvalido() throws Exception {
        mockMvc.perform(post("/api/roles").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Médico Jefe\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("DELETE /api/roles/{id} → 404 si no existe")
    void borrarNoExiste() throws Exception {
        mockMvc.perform(delete("/api/roles/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Rol no encontrado"));
    }
}
