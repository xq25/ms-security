package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RoleNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Roles por defecto por nombre (ADR-010 §5): {@code default.role.patient} y {@code default.role.doctor} son nombres,
 * no ObjectIds, así que sirven en cualquier base creada con docker/init/mongo-init.js.
 * Al arrancar comprueba que existan los roles del sistema (ADR-010 §4); si falta alguno, el servicio no arranca.
 */
@Component
public class DefaultRoles implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DefaultRoles.class);

    public static final String PATIENT_KEY = "patient";
    public static final String DOCTOR_KEY = "doctor";

    private final RoleRepository roleRepository;
    private final Map<String, String> namesByKey;

    public DefaultRoles(RoleRepository roleRepository,
            @Value("${default.role.patient:patient}") String patientRoleName,
            @Value("${default.role.doctor:doctor}") String doctorRoleName) {
        this.roleRepository = roleRepository;
        this.namesByKey = Map.of(PATIENT_KEY, patientRoleName.trim(), DOCTOR_KEY, doctorRoleName.trim());
    }

    /** El rol por defecto de esa clave ("patient" o "doctor", sin distinguir mayúsculas), si la clave existe y el rol está en la base. */
    public Optional<Role> find(String key) {
        if (key == null) return Optional.empty();
        String name = namesByKey.get(key.trim().toLowerCase());
        return name == null ? Optional.empty() : roleRepository.findByName(name);
    }

    public String nameOf(String key) {
        return namesByKey.get(key);
    }

    @Override
    public void run(ApplicationArguments args) {
        Set<String> required = new LinkedHashSet<>(RoleNames.SYSTEM);
        required.addAll(namesByKey.values());
        Set<String> present = new LinkedHashSet<>();
        roleRepository.findAll().forEach(role -> present.add(role.getName()));
        List<String> missing = required.stream().filter(name -> !present.contains(name)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Faltan roles del sistema: " + String.join(", ", missing)
                    + ". Corra docker/init/mongo-init.js sobre la base (docker/init/README.md)");
        }
        log.info("Roles del sistema presentes: {}", String.join(", ", required));
    }
}
