package backend.ms_security.platform.init;

import backend.ms_security.access.domain.RoutePattern;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * docker/init/permisos.json es la fuente única de roles y permisos (ADR-010 §6). Estas pruebas lo revisan en cada
 * build: rutas reales, el estándar {id} (ADR-013) y las reglas de la matriz que no deben romperse.
 */
class PermisosJsonTest {

    private static final Set<String> SYSTEM_ROLES = Set.of("patient", "doctor", "admin", "security-admin", "catalog-admin");
    private static final Set<String> CATALOGS = Set.of("medical-diagnostics", "primitive-datums", "medical-image-types",
            "evaluation-areas", "datasets", "dataset-categories", "diagnostic-category-datasets");

    private static JsonNode data;
    private static Set<String> securityRoutes;

    @BeforeAll
    static void load() throws Exception {
        data = new ObjectMapper().readTree(new File("docker/init/permisos.json"));
        securityRoutes = securityRoutes();
    }

    // "MÉTODO /ruta" de cada controlador de ms-security, con cada {variable} escrita {id}.
    private static Set<String> securityRoutes() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        Set<String> routes = new TreeSet<>();
        for (BeanDefinition bean : scanner.findCandidateComponents("backend.ms_security")) {
            Class<?> controller = Class.forName(bean.getBeanClassName());
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
            String prefix = base == null || base.path().length == 0 ? "" : base.path()[0];
            for (Method method : controller.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) continue;
                String[] paths = mapping.path().length == 0 ? new String[] {""} : mapping.path();
                for (String path : paths) {
                    String full = ("/" + prefix + "/" + path).replaceAll("/+", "/").replaceAll("(.)/$", "$1");
                    for (var verb : mapping.method()) {
                        routes.add(verb.name() + " " + full.replaceAll("\\{[^}]*}", "{id}"));
                    }
                }
            }
        }
        return routes;
    }

    private static List<JsonNode> permisos() {
        List<JsonNode> list = new ArrayList<>();
        data.get("permisos").forEach(list::add);
        return list;
    }

    private static String key(JsonNode p) {
        return p.get("method").asText() + " " + p.get("url").asText();
    }

    private static Set<String> roles(JsonNode p) {
        Set<String> roles = new HashSet<>();
        p.get("roles").forEach(r -> roles.add(r.asText()));
        return roles;
    }

    private static boolean isSecurity(JsonNode p) {
        return "ms-security".equals(p.get("service").asText());
    }

    @Test
    @DisplayName("los roles del sistema: en minúsculas con guiones, y admin con ese nombre exacto (ms-clasificator lo compara)")
    void rolesDelSistema() {
        Set<String> names = new HashSet<>();
        data.get("roles").forEach(r -> names.add(r.get("name").asText()));
        assertEquals(SYSTEM_ROLES, names);
        names.forEach(n -> assertTrue(n.matches("[a-z]+(-[a-z]+)*"), n));
    }

    @Test
    @DisplayName("ADR-013: cada ruta es un patrón válido con huecos {id}, sin ?; sin repetidos; solo roles del sistema")
    void estandar() {
        Set<String> seen = new HashSet<>();
        for (JsonNode p : permisos()) {
            String url = p.get("url").asText();
            assertEquals(url, RoutePattern.normalize(url).orElse(null), "patrón inválido: " + key(p));
            assertTrue(seen.add(key(p)), "repetido: " + key(p));
            assertTrue(SYSTEM_ROLES.containsAll(roles(p)), "rol desconocido en " + key(p));
            assertFalse(p.get("model").asText().isBlank(), "sin modelo: " + key(p));
        }
    }

    @Test
    @DisplayName("cada permiso de ms-security corresponde a un controlador que existe")
    void permisosDeRutasReales() {
        List<String> missing = permisos().stream().filter(PermisosJsonTest::isSecurity).map(PermisosJsonTest::key)
                .filter(k -> !securityRoutes.contains(k)).toList();
        assertEquals(List.of(), missing);
    }

    @Test
    @DisplayName("ninguna ruta protegida de ms-security queda sin decidir: tiene permiso o está en sinPermiso con su motivo")
    void rutasDecididas() {
        Set<String> decided = new HashSet<>();
        permisos().forEach(p -> decided.add(key(p)));
        data.get("sinPermiso").forEach(p -> {
            assertFalse(p.get("motivo").asText().isBlank());
            decided.add(key(p));
        });
        List<String> undecided = securityRoutes.stream()
                .filter(r -> !r.contains(" /api/public/") && !r.contains(" /getway/"))
                .filter(r -> !decided.contains(r)).toList();
        assertEquals(List.of(), undecided);
    }

    @Test
    @DisplayName("los retirados no siguen en la lista de permisos")
    void retirados() {
        Set<String> current = new HashSet<>();
        permisos().forEach(p -> current.add(key(p)));
        data.get("retirados").forEach(r -> assertFalse(current.contains(key(r)), key(r)));
    }

    @Test
    @DisplayName("patient no escribe en ms-clasificator (ADR-010)")
    void pacienteSinEscrituraClinica() {
        List<String> writes = permisos().stream()
                .filter(p -> !isSecurity(p) && roles(p).contains("patient") && !"GET".equals(p.get("method").asText()))
                .map(PermisosJsonTest::key).toList();
        assertEquals(List.of(), writes);
    }

    @Test
    @DisplayName("D-1: admin tiene todo permiso que tenga algún rol; security-admin no toca ms-clasificator")
    void administradores() {
        for (JsonNode p : permisos()) {
            if (!roles(p).isEmpty()) assertTrue(roles(p).contains("admin"), "admin sin " + key(p));
            if (!isSecurity(p)) assertFalse(roles(p).contains("security-admin"), "security-admin con " + key(p));
        }
    }

    @Test
    @DisplayName("D-2 y D-3: catalog-admin solo toca catálogos; doctor los lee y no los modifica; solo admin borra pacientes e historias")
    void catalogosYBorrados() {
        for (JsonNode p : permisos()) {
            String resource = p.get("url").asText().split("/")[2];
            String method = p.get("method").asText();
            if (roles(p).contains("catalog-admin")) assertTrue(CATALOGS.contains(resource), "catalog-admin con " + key(p));
            if (CATALOGS.contains(resource)) {
                assertTrue(roles(p).contains("catalog-admin"), "catalog-admin sin " + key(p));
                assertEquals("GET".equals(method), roles(p).contains("doctor"), "doctor en " + key(p));
            }
            if (Set.of("patients", "clinical-records").contains(resource) && "DELETE".equals(method)) {
                assertEquals(Set.of("admin"), roles(p), key(p));
            }
        }
    }
}
