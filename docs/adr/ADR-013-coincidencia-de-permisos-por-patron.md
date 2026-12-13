# ADR-013: Coincidencia de permisos por patrón de ruta

- **Estado:** Aceptado (revisado el 2026-12-13: opción B, en lugar de `PathPattern`)
- **Fecha:** 2026-12-08
- **Área:** Seguridad
- **Cierra:** D-5 y el hallazgo S-11 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
`ValidatorsService.evaluateRolePermission` (después `AuthorizationService`) reemplazaba en la URL todo ObjectId o número por `?` (`replaceAll("[0-9a-fA-F]{24}|\\d+", "?")`) y buscaba un permiso con esa URL exacta. Consecuencias:
- `/api/medical-images/undianosed/doctor/me/...` no coincide con `?`: `me` necesita su propio permiso (eso es correcto, pero no estaba escrito).
- El documento `CC10203040` queda `CC?`: hace falta un permiso por tipo de documento.
- Cualquier número dentro de cualquier tramo se vuelve comodín, aunque no sea un id: `/api/v2` queda `/api/v?` y `ana23@x.com` queda `ana?@x.com`.

La primera versión de este ADR proponía `PathPattern` de Spring. Al diseñar la fase 6 apareció un problema: en `/api/patients/{id}` el hueco acepta **cualquier palabra**, así que coincidiría con `/api/patients/count`, y un paciente con el primer permiso pasaría a ver el contador, que hoy no puede. La opción A (gana el patrón más concreto, como Spring) lo resolvía; el responsable eligió la opción B el 2026-12-12.

## Decisión
1. Un permiso es `{url, method, model}` donde `url` es un patrón de ruta (`RoutePattern`, en `access/domain`, sin librerías):
   - un **tramo fijo** (`count`, `me`) debe ser igual;
   - un **tramo con hueco** (`{id}`, o `CC{id}`: texto fijo y el hueco al final) acepta en el hueco **solo un id completo**: 24 caracteres hexadecimales (ObjectId) o un número. Una palabra nunca llena un hueco.
2. La URL real se compara tramo por tramo con los permisos del método, que se traen con **una consulta**; se concede si alguno de los roles del usuario tiene alguno de los permisos que coinciden (una consulta de existencia, [ADR-023](ADR-023-referencias-en-bloque.md)).
3. **Formato viejo:** `?` se lee como `{id}`; `/api/users/?` y `CC?` siguen funcionando sin migrar los datos.
4. **Al guardar un permiso** (`POST`/`PUT /api/permissions`), la ruta se normaliza: cada hueco (`?` o `{nombre}`) pasa a `{id}`. Una ruta mal escrita (sin `/` inicial, con tramos vacíos o barra final, caracteres no permitidos, hueco que no va al final de su tramo) o sin método responde 400. Dos permisos con el mismo método y la misma ruta normalizada son el mismo: 409, también al editar.
5. **Migración:** el script de inicialización ([ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md)) escribe los permisos como `{id}`. En la base del refactor ([ADR-017](ADR-017-base-de-datos-del-refactor.md)) convierte los existentes directamente: no hay nada desplegado que dependa del formato viejo.
6. `permissions-validation` y `authorize` no cambian de contrato: reciben la URL real, como hoy.

## Ejemplos
| Permiso guardado | Petición | Resultado |
|---|---|---|
| `/api/patients/{id}` | `GET /api/patients/6a0b…f5` | coincide |
| `/api/patients/{id}` | `GET /api/patients/count` | no coincide: hace falta `/api/patients/count` |
| `/api/users/?` (formato viejo) | `GET /api/users/6a0b…f5` | coincide |
| `/api/patients/document/CC{id}` | `GET /api/patients/document/CC10203040` | coincide, igual que antes |
| `…/doctor/me/image-type/{id}` | `GET …/doctor/me/image-type/5` | coincide: `me` es texto fijo |
| `…/doctor/{id}/image-type/{id}` | `GET …/doctor/me/image-type/5` | no coincide |
| `/api/users/email/{id}` | `GET /api/users/email/ana23@x.com` | no coincide (antes `ana?@x.com`) |

## Alternativas consideradas
- **Mantener la regex `→ ?`.** Se descarta por los problemas del contexto.
- **Opción A, `PathPattern` con el patrón más concreto.** Resuelve `count` y sirve para huecos libres como `{document}`, pero es más difícil de explicar y depende del comparador de Spring. Se prefirió la B.
- **Expresiones regulares guardadas en cada permiso.** Se descarta: difíciles de leer y de revisar en un permiso de seguridad.

## Consecuencias
- `me`, `count` y cualquier palabra fija necesitan su propio permiso, como hoy; un hueco nunca las cubre.
- La búsqueda por documento sigue con un permiso por tipo (`CC{id}`, `TI{id}`). Queda pendiente que reciba solo el número (plan, sección 10).
- La comparación es interna a ms-security; ms-clasificator no cambia (plan, 7.1).
- Autorizar sigue costando lo mismo: una consulta trae los permisos del método (86 de `GET` en Atlas, sin referencias) y la comparación es en memoria.
