# ADR-026: Usuarios fijos en el script de inicialización

- **Estado:** Aceptado
- **Fecha:** 2026-12-14 (ampliado el 2026-12-16 con médicos y pacientes)
- **Área:** Seguridad / Persistencia
- **Modifica:** [ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md), punto 6 ("Sin usuarios ni contraseñas")
- **Equivale a:** ADR-016 de ms-clasificator (`docker/init/03-usuarios-demo.sql`)
- **Origen:** entrega final del proyecto

## Contexto
- ADR-010 dejó el script sin usuarios: el primer administrador se registraba por la vía normal y después recibía el rol con `grant-admin.js`.
- Para la entrega, una instalación nueva tiene que quedar lista para entrar y probar todos los módulos (clasificación, historias clínicas, consulta del paciente) sin pasos manuales.
- ms-clasificator no tiene usuarios propios: guarda el `_id` de Mongo en `doctor.user_id` y `patient.user_id`. Para que sus datos de demostración apunten a los usuarios de ms-security, ese `_id` tiene que conocerse de antemano.

## Decisión
1. `docker/init/mongo-init.js` tiene un paso 6 con seis usuarios fijos, cada uno con un solo rol:

   | `_id` | Rol | Nombre | Correo |
   |---|---|---|---|
   | `6b22fe2235a4f33640000001` | `admin` | Felipe Buitrago Carmona | `felipe.buitrago@ucaldas.edu.co` |
   | `6b22fe2235a4f33640000002` | `admin` | Jacobo Quintero Ramirez | `jacobo.quintero54102@ucaldas.edu.co` |
   | `6b22fe2235a4f33640000003` | `doctor` | Felipe Buitrago Carmona | `felipebuitragocarmona@gmail.com` |
   | `6b22fe2235a4f33640000004` | `doctor` | Jacobo Quintero Ramirez | `jacoboq92@gmail.com` |
   | `6b22fe2235a4f33640000005` | `patient` | Felipe Buitrago Carmona | `felipebuitragocarmona+paciente@gmail.com` |
   | `6b22fe2235a4f33640000006` | `patient` | Jacobo Quintero Ramirez | `jacoboq92+paciente@gmail.com` |

2. Por cada uno, el script:
   - crea el usuario con ese `_id` si su correo no existe, con un perfil vacío y su rol;
   - si el correo ya existe, solo le asegura el perfil y el rol, y **no toca su contraseña**: una nueva corrida no deshace un cambio de contraseña;
   - si el correo ya existe con otro `_id`, lo avisa en el informe: ms-clasificator no lo enlazará.
3. Los `_id` son un contrato entre los dos scripts: el `03-usuarios-demo.sql` de ms-clasificator crea los dos médicos y los dos pacientes (con historias clínicas) con esos mismos valores. Cambiar uno exige cambiarlo en los dos.
4. La contraseña inicial va como hash PBKDF2-SHA256, con el formato de `Pbkdf2PasswordHasher` (`pbkdf2-sha256$600000$<sal>$<hash>`, ADR-012). La contraseña en claro no está en el repositorio; se entrega aparte.
5. El correo se guarda normalizado (minúsculas, sin espacios), como ADR-018.
6. `grant-admin.js` se conserva para dar `admin` a cualquier otro usuario.

## Alternativas consideradas
- **Contraseñas por variables de entorno al correr el script:** nada queda en el repositorio, pero hay que pasarlas en cada base nueva. Se descartó por simplicidad de la entrega.
- **Contraseñas en claro en el script:** cualquiera con acceso al repositorio las vería. Descartada.
- **Buscar el `_id` por correo desde ms-clasificator:** MySQL no puede consultar Mongo al inicializarse; haría falta un paso manual intermedio. Descartada.
- **Un mismo correo como médico y paciente:** mezcla los permisos de los dos roles en una sesión. Los pacientes usan una cuenta alterna con `+paciente`, que Gmail entrega en la misma bandeja.

## Consecuencias
- Quien tenga el repositorio puede intentar adivinar la contraseña a partir del hash fuera de línea; 600 000 iteraciones lo hacen lento, pero las contraseñas iniciales son sencillas. **Conviene cambiarlas después del primer ingreso** (`PUT /api/users/{id}/password`, desde el perfil del front).
- Administradores y médicos también pueden entrar con Google: el login OAuth busca el usuario por correo y abre la sesión con sus roles (ADR-014, S-7). Las cuentas `+paciente` entran solo con contraseña, porque Google devuelve el correo sin el `+paciente`.
- Si un correo ya existía en la base con otra contraseña, el script la conserva; para ponerle la inicial hay que cambiarla por la vía normal.
