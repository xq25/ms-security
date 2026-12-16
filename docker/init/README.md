# Inicialización de la base de ms-security

Scripts de `mongosh` (ADR-010 §6, ADR-013, ADR-026). Solo `mongo-init.js` crea usuarios: los seis usuarios fijos (dos `admin`, dos `doctor`, dos `patient`), con `_id` fijo y la contraseña como hash. La URI va entre comillas y no se escribe en ningún archivo del repositorio.

| Archivo | Qué hace | Cuándo |
|---|---|---|
| `permisos.json` | Fuente única de roles y permisos: la matriz de la sección 5.3 del plan con las decisiones de ADR-010. Un hueco se escribe siempre `{id}` y solo lo llena un id completo | Se edita con su PR cada vez que cambia un permiso |
| `mongo-init.js` | Aplica `permisos.json`: roles del sistema, permisos, asignaciones e índices; crea los seis usuarios fijos (ADR-026). Idempotente; informa lo que hay en la base y no está en el archivo, sin borrarlo | Al crear una base y antes de cada despliegue que cambie `permisos.json` |
| `grant-admin.js` | Da `admin` a un usuario ya registrado | Cuando otro usuario necesite ser administrador |
| `limpieza.js` | Borra datos que dejaron bugs ya corregidos (I-9: sesiones huérfanas) | A mano, cuando se migra una base vieja |

## Uso

Desde la carpeta `ms-security`, con la base en `MS_SECURITY_DB` (si falta, se usa la de la URI):

```bash
DRY_RUN=1 MS_SECURITY_DB=ms-security-refactor mongosh "<uri>" --file docker/init/mongo-init.js   # solo informa
MS_SECURITY_DB=ms-security-refactor mongosh "<uri>" --file docker/init/mongo-init.js
ADMIN_EMAIL=persona@ejemplo.com MS_SECURITY_DB=ms-security-refactor mongosh "<uri>" --file docker/init/grant-admin.js
```

En PowerShell las variables se ponen antes: `$env:MS_SECURITY_DB="ms-security-refactor"; mongosh "<uri>" --file docker/init/mongo-init.js`.

## Base nueva

1. `mongo-init.js` sobre la base vacía: crea los cinco roles del sistema, los permisos, sus asignaciones, los índices y los seis usuarios fijos (ADR-026): los administradores `felipe.buitrago@ucaldas.edu.co` y `jacobo.quintero54102@ucaldas.edu.co`, los médicos `felipebuitragocarmona@gmail.com` y `jacoboq92@gmail.com`, y los pacientes `felipebuitragocarmona+paciente@gmail.com` y `jacoboq92+paciente@gmail.com`. Sus contraseñas iniciales se entregan aparte; conviene cambiarlas después del primer ingreso.
   Los `_id` de médicos y pacientes son los mismos que usa `03-usuarios-demo.sql` de ms-clasificator: si se cambia uno, se cambia en los dos scripts.
2. Arrancar ms-security contra esa base.
3. Para otros administradores: registrarlos por la vía normal y correr `grant-admin.js` con su correo.

`PermisosJsonTest` comprueba el archivo en cada `mvnw test`: cada permiso de ms-security corresponde a un controlador, ninguna ruta de ms-security queda sin decidir, `patient` no escribe en ms-clasificator y `admin` existe con ese nombre exacto.
