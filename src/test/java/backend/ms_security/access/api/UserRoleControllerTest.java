package backend.ms_security.access.api;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.UserRepository;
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
 * Caracterización HTTP de /api/user-role (fase 2, ADR-005): controlador y servicio reales, repositorios simulados.
 */
class UserRoleControllerTest {

    private UserRoleRepository userRoleRepository;
    private RoleRepository roleRepository;
    private UserRepository userRepository;
    private MockMvc mockMvc;
    private final User user = new User("u-1", "Ana", "ana@test.local", null);
    private final Role role = new Role("r-1", "doctor", "");

    @BeforeEach
    void setUp() {
        userRoleRepository = mock(UserRoleRepository.class);
        roleRepository = mock(RoleRepository.class);
        userRepository = mock(UserRepository.class);
        when(userRoleRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        UserRoleService service = new UserRoleService(userRoleRepository, roleRepository, userRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(new UserRoleController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("GET user/{id} → 200 / 404")
    void rolesDelUsuario() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(userRoleRepository.findByUserId("u-1")).thenReturn(List.of(new UserRole(user, role)));
        mockMvc.perform(get("/api/user-role/user/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Roles del usuario obtenidos correctamente"))
                .andExpect(jsonPath("$.data[0].role.name").value("doctor"));
        mockMvc.perform(get("/api/user-role/user/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    @DisplayName("GET role/{id} → 200 / 404")
    void usuariosDelRol() throws Exception {
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        mockMvc.perform(get("/api/user-role/role/r-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Usuarios del rol obtenidos correctamente"));
        mockMvc.perform(get("/api/user-role/role/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Rol no encontrado"));
    }

    @Test
    @DisplayName("POST user/{u}/role/{r} → 200 (no 201)")
    void asignar() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        mockMvc.perform(post("/api/user-role/user/u-1/role/r-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Rol asignado al usuario correctamente"));
    }

    @Test
    @DisplayName("POST user/{u}/role/{r} → 404 con el id en el mensaje si falta el usuario o el rol")
    void asignarNoExiste() throws Exception {
        mockMvc.perform(post("/api/user-role/user/x/role/r-1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario no encontrado con ID: x"));
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        mockMvc.perform(post("/api/user-role/user/u-1/role/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Rol no encontrado con ID: x"));
    }

    @Test
    @DisplayName("BUG CONOCIDO B-4: asignar un rol que el usuario ya tiene responde 404 (debería ser 409)")
    void asignarDuplicado() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(roleRepository.findById("r-1")).thenReturn(Optional.of(role));
        when(userRoleRepository.findByUserIdAndRoleId("u-1", "r-1")).thenReturn(Optional.ofNullable(new UserRole(user, role)));
        mockMvc.perform(post("/api/user-role/user/u-1/role/r-1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("El usuario ya tiene asignado este rol"));
        verify(userRoleRepository, never()).save(any());
    }

    @Test
    @DisplayName("DELETE {id} → 200 / 404")
    void borrar() throws Exception {
        when(userRoleRepository.findById("ur-1")).thenReturn(Optional.of(new UserRole(user, role)));
        mockMvc.perform(delete("/api/user-role/ur-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Rol removido del usuario correctamente"));
        mockMvc.perform(delete("/api/user-role/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Relación usuario-rol no encontrada"));
    }
}
