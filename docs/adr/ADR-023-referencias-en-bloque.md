# ADR-023: Leer las referencias en bloque

- **Estado:** Aceptado
- **Fecha:** 2026-12-13
- **Área:** Persistencia / Rendimiento

## Contexto
- R-1: Spring Data lee cada `@DBRef` con una consulta aparte, documento por documento. Una lista de N elementos con dos referencias cuesta 1 + 2N consultas, y cada consulta a Atlas desde local tarda unos 100 ms.
- La autorización de cada petición protegida (también `authorize`, que llama ms-clasificator) leía la sesión con su usuario, volvía a leer el usuario, leía las asignaciones de rol con sus dos referencias y, por cada rol, buscaba el par rol-permiso con sus dos referencias.
- Medido el 2026-12-13 en local contra `ms-security-refactor`, con un usuario con dos roles (`Patient` y `admin`):

| Petición | Consultas | Tiempo |
|---|---|---|
| `GET /api/users/{propio}` | 13 | 1,4 s |
| `GET /api/user-role/role/{admin}` (12 asignaciones) | 39 | 4,2 s |
| `GET /api/role-permission/role/{admin}` (152 permisos) | 319 | 34,3 s |

## Decisión
1. **Listas en bloque.** `ReferenceBatchReader` (en `shared/infrastructure/persistence`) lee los documentos sin resolver sus referencias, junta los ids de cada una y trae cada colección referida con una sola consulta `$in`. Una lista cuesta 1 + una consulta por referencia, sin importar su tamaño. Lo usan las listas de `UserRole` (por usuario, por rol), `RolePermission` (por rol, por permiso), `Profile` (todos, por foto) y `Session` (todas, por usuario).
2. **Autorización.** El usuario sale de la sesión, que ya lo trae de la base, sin volver a leerlo; si no es el del token o ya no existe, el token no sirve. El permiso de todos los roles se comprueba con una sola consulta de existencia (`role.$id` en los roles del usuario y `permission.$id`), que no carga documentos.
3. **Sin cambios:** la lectura de un documento suelto (`findById`), el dominio, las respuestas JSON y el modelo de datos. Una referencia rota sigue quedando en `null`.

## Resultado
Medido igual, con el arreglo:

| Petición | Consultas | Tiempo |
|---|---|---|
| `GET /api/users/{propio}` | 8 | 1,0 s |
| `GET /api/user-role/role/{admin}` | 11 | 1,5 s |
| `GET /api/role-permission/role/{admin}` | 12 | 1,7 s |

Las respuestas de las listas y de `permissions-validation` son idénticas a las de antes.

## Alternativas consideradas
- **`@DBRef(lazy = true)`:** convertir la lista a JSON lee igual cada referencia, y los proxies perezosos pueden romper esa conversión.
- **Caché de roles y permisos:** al cambiar un permiso, el caché seguiría autorizando con datos viejos un rato; con vencimiento necesita una librería (Caffeine). Se puede proponer más adelante.
- **Cambiar `@DBRef` por ids simples:** cambia el modelo de datos y exige migrar `db_security`.

## Consecuencias
- Las listas ya no crecen en consultas con su tamaño; la autorización queda en unas 7 consultas.
- Lo que queda del tiempo es la latencia a Atlas desde local; desplegado cerca de Atlas cada consulta cuesta mucho menos.
- La consulta de existencia por `$in` sirve igual cuando la fase 6 cambie la comparación de permisos (ADR-013).
- Una lista nueva con `@DBRef` debe leerse con `ReferenceBatchReader` para no volver a R-1.
