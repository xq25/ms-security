# ADR-017: Base de datos del refactor

- **Estado:** Aceptado
- **Fecha:** 2026-12-12
- **Área:** Persistencia / Pruebas

## Contexto
- ms-security usa una sola base en Atlas, `db_security`, que comparten el entorno local y lo que ya está desplegado.
- La fase 6 cambia datos (nombres de rol, formato de permisos, índices). Hacerlo sobre `db_security` rompería lo desplegado, que todavía compara permisos con `?` ([ADR-013](ADR-013-coincidencia-de-permisos-por-patron.md)).
- Las pruebas manuales ([PRUEBAS-PENDIENTES](../refactor/PRUEBAS-PENDIENTES.md)) crean usuarios, sesiones y asignaciones de prueba.
- ms-clasificator guarda en MySQL los ids de usuario de ms-security: una base vacía deja a sus doctores y pacientes sin usuario.

## Decisión
1. **`db_security` no se toca** durante el refactor: solo se lee (exportar, comparar).
2. **`ms-security-refactor`**, en el mismo cluster: copia de `db_security` con los mismos ids (todas las colecciones; `session` se copió después, para probar la lectura de sesiones viejas). Es la base del trabajo diario, de las pruebas manuales y del script de la fase 6. ms-clasificator sigue ligado a los mismos usuarios sin cambios.
3. **No hay una tercera base** (revisado el 2026-12-13). `ms-security-refactor` es la base nueva del refactor. El criterio "base nueva levantada solo con el script" (fase 6) se prueba en una base temporal que se borra al terminar la prueba.
4. La copia se hace con `mongosh` documento por documento (sin herramientas nuevas). Las referencias `@DBRef` no guardan el nombre de la base, así que apuntan a la copia.
5. **Datos de prueba** (usuarios `prueba-…@example.com`, roles asignados a mano) solo en `ms-security-refactor`. Sus contraseñas y tokens no se versionan.
6. Cambiar de base es configuración: `spring.mongodb.database` en local y `MONGO_DATABASE` en el `.env` de Docker ([INTEGRACION-PENDIENTE](../refactor/INTEGRACION-PENDIENTE.md), I-5).
7. Al terminar el refactor, el responsable decide si se queda con `ms-security-refactor` y borra `db_security`. El borrado lo hace el responsable, no el refactor.

## Alternativas consideradas
- **Trabajar sobre `db_security` con permisos viejos y nuevos conviviendo.** Funciona, pero mezcla datos de prueba con los reales y obliga a una limpieza posterior.
- **Solo una base vacía.** Prueba el script, pero rompe el vínculo con ms-clasificator.
- **Mongo local en Docker.** Agrega un contenedor y no reproduce Atlas (latencia, versión).

## Consecuencias
- Lo desplegado sigue funcionando mientras dure el refactor.
- La copia queda desactualizada respecto a `db_security`: lo que se cree en la vieja después del 2026-12-12 no está en la nueva. Si hace falta, se vuelve a copiar.
- El usuario `atlasAdmin` de la URI local puede crear y borrar bases; las operaciones sobre Atlas se hacen con scripts revisados y sin mostrar la URI.
