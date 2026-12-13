package backend.ms_security.access.domain;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ruta de un permiso escrita como patrón (ADR-013, opción B). Se compara tramo por tramo con la ruta real:
 * <ul>
 *   <li>un tramo fijo ({@code count}, {@code me}) debe ser igual;</li>
 *   <li>un tramo con hueco ({@code {id}}, o {@code CC{id}}: texto fijo y luego el hueco) acepta solo un id completo
 *       en el lugar del hueco: 24 caracteres hexadecimales (ObjectId) o un número. Una palabra nunca llena un hueco,
 *       así {@code /api/patients/{id}} no da acceso a {@code /api/patients/count}.</li>
 * </ul>
 * El formato viejo {@code ?} se lee como {@code {id}}: {@code /api/users/?} y {@code CC?} siguen funcionando.
 * Corrige S-11: antes cualquier número dentro de cualquier tramo se volvía comodín ({@code ana23@x.com} → {@code ana?@x.com}).
 */
public final class RoutePattern {

    private static final Pattern ID = Pattern.compile("[0-9a-fA-F]{24}|[0-9]+");
    // Un tramo válido: texto fijo opcional y, al final, como mucho un hueco {nombre} o el ? viejo.
    private static final Pattern SEGMENT = Pattern.compile("([A-Za-z0-9._~@:-]*)(\\{[A-Za-z][A-Za-z0-9_]*\\}|\\?)?");
    private static final String NORMALIZED_HOLE = "{id}";

    private RoutePattern() {
    }

    /** Si la ruta real coincide con el patrón guardado en el permiso. Un patrón mal escrito no coincide con nada. */
    public static boolean matches(String pattern, String path) {
        if (pattern == null || path == null || !pattern.startsWith("/") || !path.startsWith("/")) return false;
        String[] expected = pattern.split("/", -1);
        String[] actual = path.split("/", -1);
        if (expected.length != actual.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (!segmentMatches(expected[i], actual[i])) return false;
        }
        return true;
    }

    /**
     * El patrón listo para guardar: cada hueco ({@code ?} o {@code {nombre}}) pasa a {@code {id}}. Vacío si el patrón
     * está mal escrito: sin {@code /} inicial, con tramos vacíos, caracteres no permitidos o un hueco que no va al
     * final de su tramo.
     */
    public static Optional<String> normalize(String pattern) {
        if (pattern == null) return Optional.empty();
        String trimmed = pattern.trim();
        if (!trimmed.startsWith("/")) return Optional.empty();
        if (trimmed.equals("/")) return Optional.of(trimmed);
        String[] segments = trimmed.substring(1).split("/", -1);
        StringBuilder normalized = new StringBuilder();
        for (String segment : segments) {
            Matcher m = SEGMENT.matcher(segment);
            if (segment.isEmpty() || !m.matches()) return Optional.empty();
            normalized.append('/').append(m.group(1)).append(m.group(2) == null ? "" : NORMALIZED_HOLE);
        }
        return Optional.of(normalized.toString());
    }

    private static boolean segmentMatches(String expected, String actual) {
        Matcher m = SEGMENT.matcher(expected);
        if (!m.matches()) return false;
        if (m.group(2) == null) return expected.equals(actual);
        String prefix = m.group(1);
        return actual.startsWith(prefix) && ID.matcher(actual.substring(prefix.length())).matches();
    }
}
