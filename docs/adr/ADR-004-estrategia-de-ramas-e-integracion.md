# ADR-004: Estrategia de ramas, integración vía PR y manejo de decisiones

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Gobierno
- **Equivale a:** ms-clasificator ADR-005 y ADR-006
- **Cierra:** D-8 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
El refactor se aplica en fases ([plan](../refactor/PLAN-REFACTOR.md), sección 9) y cada actividad debe poder revisarse y revertirse por separado. `main` no debe recibir cambios parciales.

Al iniciar, `main` (`2f5ef01`) era la única rama con `authorize` y el plan. Otras ramas tienen trabajo que nunca llegó a `main`: `Contenerizacion` (`0c28fc7`, paginación de usuarios, roles y permisos) y `feature/dockerize` (Actuator y un ajuste a la validación de permisos con host:port).

## Decisión
1. **Rama de integración: `feat/re-estructuracion`**, creada desde `main` en `2f5ef01`. Mientras dure el refactor funciona como la nueva `main`: allí se integra y se prueba.
2. **Ramas de actividad**, que salen de `feat/re-estructuracion` y vuelven a ella:

   | Prefijo | Uso | Ejemplo |
   |---------|-----|---------|
   | `docs/` | Solo documentación | `docs/fase-0-adr` |
   | `test/` | Solo pruebas | `test/caracterizacion-auth` |
   | `refactor/` | Cambios estructurales sin cambiar comportamiento | `refactor/fase-2-paquetes` |
   | `feat/` | Funcionalidad nueva | `feat/script-inicializacion` |
   | `fix/` | Corrección de bugs o de seguridad | `fix/registro-rol-por-defecto` |

   No se usa `feat/re-estructuracion/<actividad>`: Git no permite que coexistan `a/b` y `a/b/c`.
3. **Integración vía Pull Request** con base `feat/re-estructuracion`, nunca `main`. Flujo por actividad:
   ```
   git switch feat/re-estructuracion
   git pull --ff-only
   git switch -c <prefijo>/<actividad>
   # trabajo y commits; debe compilar y pasar las pruebas
   git push -u origin <prefijo>/<actividad>
   ```
   Si `feat/re-estructuracion` avanza mientras la rama está abierta, se actualiza con merge desde ella. No se hace rebase de ramas publicadas.
4. **Responsabilidades del asistente (Claude):**
   - Puede crear ramas de actividad, hacer commit y publicarlas (`push`), y entrega la descripción del PR lista.
   - **No** abre, aprueba ni integra PR; **no** hace merge local ni `push` a `feat/re-estructuracion` ni a `main`.
   - **No** agrega dependencias sin aprobación ([ADR-003](ADR-003-politica-de-dependencias.md)).
   - Antes de aplicar un cambio, lo explica con un ejemplo y espera la autorización del responsable.
5. **Manejo de decisiones durante la implementación:**
   - Los ADR de la fase 0 se escriben juntos en un solo PR.
   - Si en la implementación aparece un bug o una decisión de negocio, se explica con un ejemplo, el responsable decide, y el ADR (nuevo o el que reemplaza a otro) va **dentro de la rama de implementación**, sin PR aparte.
   - Un ADR aceptado no se edita: si la decisión cambia, se escribe uno nuevo con `Reemplaza a` / `Modifica a`, y el viejo cambia solo su estado.
6. **Cierre:** al terminar el refactor, `feat/re-estructuracion` se integra en `main` y se eliminan las ramas de actividad ya integradas.

## Alternativas consideradas
- **Trabajar directo sobre `main` con PR por actividad.** Se descarta: `main` quedaría con estados intermedios del refactor.
- **Un PR por ADR.** Se descarta por decisión del responsable: hace lenta la fase 0 sin mejorar la revisión.
- **Partir de `Contenerizacion`.** Se descarta: no tiene `authorize` ni el plan.

## Consecuencias
- `main` queda estable hasta el final y cada actividad se revisa y revierte por separado.
- Si `main` recibe cambios durante el refactor, se traen a `feat/re-estructuracion`.
- Las ramas viejas (`Contenerizacion`, `feature/dockerize` y las de 2026-03 a 2026-05) quedan fuera del flujo. Traer la paginación o Actuator es una actividad `feat/` aparte, si el responsable lo decide.
