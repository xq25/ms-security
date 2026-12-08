package backend.ms_security.platform.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import jakarta.annotation.PostConstruct; // ✅ Jakarta EE (Spring Boot 3.x / Java 17+)
import java.io.InputStream;

@Configuration
public class FirebaseConfig {

    private static final Logger log = LoggerFactory.getLogger(FirebaseConfig.class);

    @PostConstruct
    public void initFirebase() {
        try {
            if (FirebaseApp.getApps().isEmpty()) {

                // ClassPathResource lee el archivo desde src/main/resources/ correctamente
                InputStream serviceAccount =
                        new ClassPathResource("serviceAccountKey.json").getInputStream();

                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                        .build();

                FirebaseApp.initializeApp(options);
                log.info("Firebase inicializado correctamente");

            } else {
                log.info("Firebase ya estaba inicializado");
            }
        } catch (Exception e) {
            log.error("Error al inicializar Firebase", e);
        }
    }
}