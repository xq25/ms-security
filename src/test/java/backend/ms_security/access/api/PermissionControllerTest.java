package backend.ms_security.access.api;

import backend.ms_security.access.application.PermissionService;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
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
 * Caracterización HTTP de /api/permissions (fase 2, ADR-005): controlador y servicio reales, repositorios simulados.
 */
class PermissionControllerTest {

    private static final String BODY = "{\"url\":\"/api/roles\",\"method\":\"GET\",\"model\":\"Role\"}";

    private PermissionRepository permissionRepository;
    private MockMvc mockMvc;
    private Permission permission;

    @BeforeEach
    void setUp() {
        permissionRepository = mock(PermissionRepository.class);
        when(permissionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        PermissionService service = new PermissionService(permissionRepository, mock(RolePermissionRepository.class));
        mockMvc = MockMvcBuilders.standaloneSetup(new PermissionController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        permission = new Permission();
        permission.setId("p-1");
        permission.setUrl("/api/roles");
    }

    @Test
    @DisplayName("GET /api/permissions → 200")
    void listar() throws Exception {
        when(permissionRepository.findAll()).thenReturn(List.of(permission));
        mockMvc.perform(get("/api/permissions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permisos obtenidos correctamente"))
                .andExpect(jsonPath("$.data[0].url").value("/api/roles"));
    }

    @Test
    @DisplayName("GET /api/permissions/{id} → 200 si existe")
    void buscarExiste() throws Exception {
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(permission));
        mockMvc.perform(get("/api/permissions/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permiso encontrado"));
    }

    @Test
    @DisplayName("GET /api/permissions/{id} → 404 si no existe")
    void buscarNoExiste() throws Exception {
        mockMvc.perform(get("/api/permissions/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Permiso no encontrado"));
    }

    @Test
    @DisplayName("POST /api/permissions → 201")
    void crear() throws Exception {
        mockMvc.perform(post("/api/permissions").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Permiso creado correctamente"))
                .andExpect(jsonPath("$.data.method").value("GET"));
    }

    @Test
    @DisplayName("POST /api/permissions → 409 si ya existe la misma url y método")
    void crearDuplicado() throws Exception {
        when(permissionRepository.findByUrlAndMethod("/api/roles", "GET")).thenReturn(Optional.ofNullable(permission));
        mockMvc.perform(post("/api/permissions").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("El permiso con esas características ya existe"));
        verify(permissionRepository, never()).save(any());
    }

    @Test
    @DisplayName("PUT /api/permissions/{id} → 200 si existe")
    void actualizar() throws Exception {
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(permission));
        mockMvc.perform(put("/api/permissions/p-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permiso actualizado correctamente"))
                .andExpect(jsonPath("$.data.model").value("Role"));
    }

    @Test
    @DisplayName("PUT /api/permissions/{id} → 404 si no existe")
    void actualizarNoExiste() throws Exception {
        mockMvc.perform(put("/api/permissions/x").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Permiso no encontrado"));
    }

    @Test
    @DisplayName("DELETE /api/permissions/{id} → 200 / 404")
    void borrar() throws Exception {
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(permission));
        mockMvc.perform(delete("/api/permissions/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permiso eliminado correctamente"));
        mockMvc.perform(delete("/api/permissions/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Permiso no encontrado"));
    }
}
