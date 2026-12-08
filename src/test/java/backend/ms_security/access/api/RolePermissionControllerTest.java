package backend.ms_security.access.api;

import backend.ms_security.access.application.RolePermissionService;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.infrastructure.persistence.PermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RolePermissionRepository;
import backend.ms_security.access.infrastructure.persistence.RoleRepository;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
 * Caracterización HTTP de /api/role-permission (fase 2, ADR-005): controlador y servicio reales, repositorios simulados.
 */
class RolePermissionControllerTest {

    private RolePermissionRepository rolePermissionRepository;
    private RoleRepository roleRepository;
    private PermissionRepository permissionRepository;
    private MockMvc mockMvc;
    private final Role role = new Role("r-1", "doctor", "");
    private Permission permission;

    @BeforeEach
    void setUp() {
        rolePermissionRepository = mock(RolePermissionRepository.class);
        roleRepository = mock(RoleRepository.class);
        permissionRepository = mock(PermissionRepository.class);
        when(rolePermissionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        RolePermissionService service = new RolePermissionService(rolePermissionRepository, roleRepository, permissionRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(new RolePermissionController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        permission = new Permission();
        permission.setId("p-1");
    }

    @Test
    @DisplayName("GET role/{id} y permission/{id} → 200, sin comprobar que existan")
    void consultas() throws Exception {
        when(rolePermissionRepository.getPermissionsByRole("r-1")).thenReturn(List.of(new RolePermission(role, permission)));
        mockMvc.perform(get("/api/role-permission/role/r-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permisos del rol obtenidos correctamente"))
                .andExpect(jsonPath("$.data[0].role.id").value("r-1"));
        mockMvc.perform(get("/api/role-permission/permission/no-existe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Roles del permiso obtenidos correctamente"));
    }

    @Test
    @DisplayName("POST role/{r}/permission/{p} → 200 (no 201)")
    void asignar() throws Exception {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(permissionRepository.findById("p-1")).thenReturn(Optional.of(permission));
        mockMvc.perform(post("/api/role-permission/role/r-1/permission/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Permiso asignado al rol correctamente"));
    }

    @Test
    @DisplayName("POST role/{r}/permission/{p} → 404 si falta el rol o el permiso")
    void asignarNoExiste() throws Exception {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        mockMvc.perform(post("/api/role-permission/role/r-1/permission/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Rol o permiso no encontrado"));
    }

    @Test
    @DisplayName("DELETE {id} → 200 / 404")
    void borrar() throws Exception {
        when(rolePermissionRepository.findById("rp-1")).thenReturn(Optional.of(new RolePermission(role, permission)));
        mockMvc.perform(delete("/api/role-permission/rp-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permiso removido del rol correctamente"));
        mockMvc.perform(delete("/api/role-permission/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Relación rol-permiso no encontrada"));
    }
}
