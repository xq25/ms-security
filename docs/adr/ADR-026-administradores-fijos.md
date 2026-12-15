# ADR-026: Administradores fijos en el script de inicialización

- **Estado:** Aceptado
- **Fecha:** 2026-12-14
- **Área:** Seguridad / Persistencia
- **Modifica:** [ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md), punto 6 ("Sin usuarios ni contraseñas")
- **Origen:** entrega final del proyecto

## Contexto
- ADR-010 dejó el script sin usuarios: el primer administrador se registraba por la vía normal y después recibía el rol con `grant-admin.js`.
- Para la entrega, una base nueva tiene que quedar lista para entrar sin pasos manuales, con dos administradores conocidos: Felipe Buitrago Carmona (`felipe.buitrago@ucaldas.edu.co`) y Jacobo Quintero Ramirez (`jacobo.quintero54102@ucaldas.edu.co`).

## Decisión
1. `docker/init/mongo-init.js` tiene un paso 6 que, por cada administrador fijo:
   - crea el usuario si su correo no existe, con un perfil vacío y el rol `admin`;
   - si el correo ya existe, solo le asegura el perfil y el rol `admin`, y **no toca su contraseña**: una nueva corrida no deshace un cambio de contraseña.
2. La contraseña inicial va en el script como hash PBKDF2-SHA256, con el formato de `Pbkdf2PasswordHasher` (`pbkdf2-sha256$600000$<sal>$<hash>`, ADR-012). La contraseña en claro no está en el repositorio; se entrega aparte.
3. El correo se guarda normalizado (minúsculas, sin espacios), como ADR-018.
4. `grant-admin.js` se conserva para dar `admin` a cualquier otro usuario.

## Alternativas consideradas
- **Contraseñas por variables de entorno al correr el script:** nada queda en el repositorio, pero hay que pasarlas en cada base nueva. Se descartó por simplicidad de la entrega.
- **Contraseñas en claro en el script:** cualquiera con acceso al repositorio las vería. Descartada.

## Consecuencias
- Quien tenga el repositorio puede intentar adivinar la contraseña a partir del hash fuera de línea; 600 000 iteraciones lo hacen lento, pero las contraseñas iniciales son sencillas. **Conviene cambiarlas después del primer ingreso** (`PUT /api/users/{id}/password`, desde el perfil del front).
- Los administradores también pueden entrar con Google: el login OAuth busca el usuario por correo y abre la sesión con sus roles (ADR-014, S-7).
- Si un correo ya existía en la base con otra contraseña, el script la conserva; para ponerle la inicial hay que cambiarla por la vía normal.
