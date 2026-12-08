# ADR-005: Estrategia de pruebas (caracterización primero)

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Calidad
- **Equivale a:** ms-clasificator ADR-008

## Contexto
ms-security tiene tres pruebas: `contextLoads` (necesita Mongo y Firebase), `ValidatorsServiceTest` y `SecurityControllerAuthorizeTest`. Los hallazgos del [plan](../refactor/PLAN-REFACTOR.md) salen de leer el código; varios están marcados "a confirmar". El refactor cambia casi todos los archivos sin querer cambiar comportamiento, y ms-clasificator depende de cinco rutas de este servicio (plan, 7.1).

## Decisión

### 1. Pruebas unitarias sin Spring
- JUnit 5, Mockito y AssertJ, que ya traen las dependencias de prueba de Spring Boot. **No se agregan dependencias** ([ADR-003](ADR-003-politica-de-dependencias.md)).
- `@ExtendWith(MockitoExtension.class)`; se simulan repositorios, puertos y servicios externos.
- Los controladores se prueban con MockMvc en modo standalone, como `SecurityControllerAuthorizeTest`.

### 2. Caracterización primero (fase 1)
- Antes de mover código, cada servicio y el `SecurityInterceptor` tienen pruebas que fijan el comportamiento **actual**: resultado, mensaje exacto, código HTTP y efectos (qué se guarda y qué no).
- Los bugs y hallazgos se fijan también: el `@DisplayName` lleva `BUG CONOCIDO` y el hallazgo se registra en `docs/bugs-conocidos.md` con su código del plan (P-n, S-n).
- Los hallazgos "a confirmar" (S-3, S-7, P-4 con `password: null`) se confirman o descartan con una prueba antes de corregirlos.
- Al corregir un bug en una rama `fix/`, su prueba se modifica en el mismo PR, de forma visible en el diff.

### 3. Pruebas de contrato con ms-clasificator
Fijan, y deben pasar sin cambios en todas las fases:
- `POST /api/public/security/authorize`: siempre `200`; `data` con `allowed`, `userId` (presente aunque sea `null`) y `roles`.
- `GET getway/security/api/{userId}/exist`, `POST .../{userId}/assign-role/{doctor|patient}`, `GET .../get-name/{userId}`, `GET .../get-email/{userId}`: rutas, forma del `ApiResponse`, `401` con `secretKey` inválida y `404` si no existe.
- `GET /api/public/internal/exist-relation/{userId}` como llamada saliente: URL y manejo de la respuesta.

### 4. Lectura de documentos con `_class` viejo
Una prueba con `MappingMongoConverter` (sin base de datos) lee un documento cuyo `_class` es `backend.ms_security.Models.User` y comprueba que se carga en la clase nueva. Se escribe en la fase 1 y se mantiene después de mover las clases ([ADR-001](ADR-001-arquitectura-hexagonal-por-feature.md)).

### 5. Convenciones
- Ubicación: `src/test/java/backend/ms_security/<feature>/<capa>/<Clase>Test.java`. Hasta la fase 2, junto a la clase actual.
- Un `@Nested` por método público y `@DisplayName` en español.
- `contextLoads` se deja como está; el comando de pruebas unitarias lo excluye por patrón.

## Alternativas consideradas
- **Pruebas de integración con Mongo real (Testcontainers o embebido).** Cubren consultas y adaptadores, pero requieren dependencias nuevas. Pendiente de aprobación.

## Consecuencias
- El refactor tiene una red de seguridad que no depende del entorno.
- Los hallazgos del plan quedan confirmados o descartados con evidencia.
- Consultas de Mongo y adaptadores HTTP reales se siguen verificando con el arranque y con la prueba integrada antes de cada despliegue (plan, 7.1).
