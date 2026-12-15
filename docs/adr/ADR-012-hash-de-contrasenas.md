# ADR-012: Hash de contraseñas con PBKDF2 y migración en el login

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad / Persistencia
- **Cierra:** D-4 y el hallazgo S-6 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
`EncryptionService` guarda las contraseñas con SHA-256 sin sal y las compara con `equals`. Dos usuarios con la misma contraseña tienen el mismo hash, y si la base se filtra los hashes se revierten con tablas precalculadas.

Un hash no se puede deshacer: para pasar a otro algoritmo hace falta la contraseña en texto plano, y solo se tiene cuando el usuario inicia sesión.

El despliegue arrancará con una **base de datos nueva**; la base actual de Atlas solo se usa mientras tanto.

## Decisión
1. **Algoritmo:** PBKDF2 con HMAC-SHA256 (`javax.crypto`, incluido en el JDK; sin dependencias, [ADR-003](ADR-003-politica-de-dependencias.md)).
   - Sal aleatoria de 16 bytes por contraseña (`SecureRandom`).
   - 600 000 iteraciones (recomendación de OWASP para PBKDF2-HMAC-SHA256), configurable.
   - Formato guardado: `pbkdf2-sha256$<iteraciones>$<sal en Base64>$<hash en Base64>`. Guardar las iteraciones permite subirlas sin romper los hashes viejos.
   - Comparación en tiempo constante (`MessageDigest.isEqual`).
2. **Todo hash nuevo** (registro, cambio de contraseña, reset) se guarda con PBKDF2.
3. **Migración en el login, solo mientras exista la base actual:**
   - Si el hash guardado es SHA-256 (64 caracteres hexadecimales), se verifica con SHA-256.
   - Si la contraseña es correcta, se calcula PBKDF2 y se guarda. Pasa una sola vez por usuario.
   - La lógica vive en el adaptador de `PasswordHasher` ([ADR-007](ADR-007-puertos-hacia-servicios-externos.md)).
4. **Retiro:** cuando el despliegue use la base nueva, el soporte de SHA-256 se elimina con un ADR que reemplace el punto 3. Un usuario viejo que quede entra con "olvidé mi contraseña".

## Implementación (`fix/s6-pbkdf2`, 2026-12-11)
- **`Pbkdf2PasswordHasher`** reemplaza a `Sha256PasswordHasher`, que se elimina. Las iteraciones salen de `password.pbkdf2.iterations` (por defecto 600 000; con menos de 1 el servicio no arranca).
- **El puerto `PasswordHasher` gana `needsRehash(hash)`.** Devuelve true para un SHA-256 viejo o un PBKDF2 con menos iteraciones que las configuradas. Así el adaptador decide qué es viejo y `Login` solo guarda el hash nuevo.
- **`matches`** devuelve false, sin excepción, si la contraseña o el hash son null o el formato es desconocido. Solo reconoce SHA-256 en minúsculas, como lo guarda la base actual.
- **Si guardar el hash nuevo falla, el login sigue** y se reintenta en el siguiente.
- **Tiempo igual con correo inexistente:** con PBKDF2, rechazar un correo inexistente sería mucho más rápido que una contraseña incorrecta, y el tiempo revelaría qué correos existen. `Login` compara contra un hash de relleno calculado al arrancar.
- **Login OAuth:** el hash de `"OAUTH_USER"` de los usuarios nuevos también sale con PBKDF2. S-7 se corrige en `fix/s7-oauth-sin-contrasena`.

## Alternativas consideradas
- **Hash envuelto (`PBKDF2(SHA-256(clave))` aplicado a toda la base de una vez).** Protege todos los hashes de inmediato, pero solo tiene sentido si la base actual se conserva; con una base nueva deja el paso SHA-256 en el código sin beneficio.
- **BCrypt o Argon2 vía `spring-security-crypto`.** Son buenas opciones, pero requieren aprobar una dependencia; PBKDF2 cumple sin ella.
- **Obligar a todos a resetear la contraseña.** Se descarta: molesto e innecesario con la migración en el login.

## Consecuencias
- El login tarda más (del orden de cientos de milisegundos por intento); es el costo buscado contra la fuerza bruta.
- Los usuarios de la base actual que no vuelvan a iniciar sesión conservan su hash SHA-256 hasta el retiro.
- Las contraseñas de usuarios OAuth se tratan en [ADR-014](ADR-014-autenticacion-y-sesiones.md).
