# ADR-024: Errores inesperados con ApiResponse

- **Estado:** Aceptado
- **Fecha:** 2026-12-14
- **Área:** API / Errores
- **Cierra:** D-10 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
- En la fase 2, `GlobalExceptionHandler` tradujo las excepciones de dominio a `ApiResponse` y dejó los errores inesperados con el cuerpo por defecto de Spring (`{timestamp, status, error, path}`).
- El front lee `err.error.message` en todas sus alertas: ante un 500 de Spring no encuentra mensaje y muestra "Error desconocido".
- El cuerpo por defecto no debe llevar detalles internos; el `ApiResponse` tampoco.

## Decisión
1. Un manejador de `Exception` responde **500** con `{success:false, message:"Ocurrió un error inesperado. Intenta de nuevo más tarde."}`. Nunca el mensaje de la excepción, que puede llevar datos internos (una URI, un id, una consulta).
2. El error completo, con su traza, va al log con nivel `error` (`GlobalExceptionHandler`), sin cambiar las reglas de S-8.
3. Los errores de Spring que ya tienen su código **se relanzan** y Spring responde como siempre: los que implementan `ErrorResponse` (405, 415, 404 de ruta, 413, cabecera faltante), `TypeMismatchException` (400 por un parámetro con formato inválido) y los anotados con `@ResponseStatus`.
4. No aplica a `SecurityInterceptor`, que responde antes del controlador.

## Alternativas consideradas
- **Dejar el cuerpo de Spring.** El front no muestra un mensaje útil.
- **Responder el mensaje de la excepción.** Expone detalles internos.

## Consecuencias
- Un 500 se ve igual que el resto de errores de la API; el front lo muestra (integración del refactor, F-5).
- Si una excepción de Spring nueva no implementa `ErrorResponse`, responde 500 en lugar de su código: se agrega a la lista del punto 3.
