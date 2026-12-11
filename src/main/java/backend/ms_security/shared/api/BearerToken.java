package backend.ms_security.shared.api;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Lee el token de la cabecera Authorization ("Bearer &lt;token&gt;"). Único lugar donde se lee esa cabecera
 * (ADR-007). S-8: nunca se registra su valor (ADR-015).
 */
public final class BearerToken {

    private static final String PREFIX = "Bearer ";

    private BearerToken() {
    }

    /** Token sin el prefijo, o null si la cabecera falta o no empieza por "Bearer ". */
    public static String from(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            return header.substring(PREFIX.length());
        }
        return null;
    }
}
