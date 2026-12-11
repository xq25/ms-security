# ADR-002: Convención de nombres y paquetes; preservar contrato al renombrar

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Código
- **Equivale a:** ms-clasificator ADR-003

## Contexto
La reorganización por feature ([ADR-001](ADR-001-arquitectura-hexagonal-por-feature.md)) mueve y renombra casi todas las clases. Hoy los nombres son inconsistentes:

- paquetes en mayúscula y en plural (`Controllers`, `Services`, `Models`, `Repositories`, `GetwaySecurity`), contra la convención Java;
- el error ortográfico `Getway` en clases y en la ruta `getway/security/api/**`;
- nombres que no dicen qué hacen (`ValidatorsService` resuelve el usuario del token y además decide permisos; `EncryptionService` solo hashea contraseñas).

Renombrar puede romper sin querer tres cosas: las colecciones de Mongo (que hoy toman el nombre de la clase), el JSON que consume el front y las rutas que usan el front y ms-clasificator.

## Decisión

### Paquetes
- El paquete raíz se mantiene: `backend.ms_security`. Ya está en minúscula y cambiarlo no aporta nada.
- Todos los paquetes van en minúscula y en singular, según [ADR-001](ADR-001-arquitectura-hexagonal-por-feature.md).

### Clases
- Sufijos en singular: `XService`, `XController`, `XMapper`, `XRepository` (puerto), `XMongoRepository` (Spring Data), `XPersistenceAdapter`.
- DTOs: `XCreateDTO`, `XUpdateDTO`, `XResponseDTO`, `XSummaryDTO`.
- `Gateway` en lugar de `Getway` en los nombres de clase.

### Renombres previstos

| Antes | Después | Motivo |
|-------|---------|--------|
| `SecurityGetwayController` / `SecurityGetwayService` | `integration/api/InternalController` / `integration/application/InternalService` | Endpoints para otros microservicios |
| `ValidatorsService` | `access/application/AuthorizationService` + `platform/security/CurrentActor` | Separa "quién es" de "qué puede hacer" |
| `EncryptionService` | Puerto `PasswordHasher` y su adaptador ([ADR-012](ADR-012-hash-de-contrasenas.md)) | Describe lo que hace |
| `JwtService` | Puertos `TokenIssuer` / `TokenVerifier` y adaptador `JjwtTokenAdapter` | [ADR-007](ADR-007-puertos-hacia-servicios-externos.md) |
| `SecurityService` | Un caso de uso por clase en `auth/application` (`RegisterUser`, `Login`, `LoginOAuth`, `VerifySecondFactor`, `ResetPassword`, `Logout`) y `access/application/AuthorizationService` | SRP |

El detalle de cada renombre se ajusta en la rama que lo implementa; la regla es la de esta sección.

### Invariantes del renombre (contratos que NO cambian)
1. **Colecciones de Mongo:** cada `@Document` fija su colección con su nombre actual (`@Document(collection = "user")`, `"profile"`, `"session"`, `"role"`, `"permission"`, `"rolePermission"`, `"userRole"`). Los nombres de campo no cambian.
2. **Rutas:** las rutas de los controladores no cambian, incluida `getway/security/api/**` con su error ortográfico ([plan](../refactor/PLAN-REFACTOR.md), 7.1, condición 3).
3. **JSON:** los nombres de los campos que ve el front no cambian, salvo los cambios decididos por ADR (por ejemplo, que `password` deje de salir, [ADR-009](ADR-009-la-contrasena-nunca-sale.md)).
4. **Propiedades de configuración:** `jwt.*`, `ms.secret.key`, `clasificator.url`, `notifications.url`, `captcha.key` conservan su nombre. Un cambio de nombre o de valor se decide con su ADR.

## Alternativas consideradas
- **Renombrar el paquete raíz a `backend.mssecurity`** (como ms-clasificator). Se descarta: toca todos los archivos sin beneficio y el actual ya cumple la convención.
- **Corregir la ruta `getway` a `gateway`.** Se descarta en este refactor: rompe a ms-clasificator. Queda como mejora futura (decisión del 2026-12-11, [plan, sección 10](../refactor/PLAN-REFACTOR.md)): ADR en ambos repositorios y conviviendo las dos rutas.

## Consecuencias
- Los movimientos se hacen con `git mv` para conservar el historial.
- Mientras la ruta conserve `getway`, conviven `Gateway` en las clases y `getway` en la URL.
- El campo `_class` de los documentos ya guardados apunta al paquete viejo. Ver [ADR-001](ADR-001-arquitectura-hexagonal-por-feature.md) y [ADR-005](ADR-005-estrategia-de-pruebas.md).
