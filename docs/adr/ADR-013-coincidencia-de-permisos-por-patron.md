# ADR-013: Coincidencia de permisos por patrón de ruta

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad
- **Cierra:** D-5 y el hallazgo S-11 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
`ValidatorsService.evaluateRolePermission` reemplaza en la URL todo ObjectId o número por `?` (`replaceAll("[0-9a-fA-F]{24}|\\d+", "?")`) y compara con el permiso guardado. Consecuencias:
- `/api/medical-images/undianosed/doctor/me/...` no coincide con `?`: `me` necesita su propio permiso.
- El documento `CC10203040` queda `CC?`: hace falta un permiso por tipo de documento.
- Cualquier segmento numérico de cualquier ruta se vuelve comodín, aunque no sea un id.

## Decisión
1. Un permiso es `{url, method, model}` donde `url` es un **patrón de ruta de Spring** (`PathPattern`, incluido en Spring Web): `/api/patients/{id}`, `/api/patients/document/{document}`.
2. La URL real de la petición se compara con cada patrón del rol con `PathPatternParser`; el método debe coincidir exactamente. Sin coincidencia, se niega.
3. **Compatibilidad con la pantalla de permisos del front:** al guardar un permiso, un segmento `?` se convierte en `{id}`. El front puede seguir escribiendo `?` mientras se actualiza.
4. **Migración:** el script de inicialización ([ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md)) escribe los permisos ya como patrones y convierte los existentes en Atlas. Los casos especiales (`CC?`, `TI?`) se reemplazan por un solo patrón.
5. `permissions-validation` y `authorize` no cambian de contrato: reciben la URL real, como hoy.

## Alternativas consideradas
- **Mantener la regex `→ ?`.** Se descarta por los problemas del contexto.
- **Expresiones regulares guardadas en cada permiso.** Se descarta: difíciles de leer y de revisar en un permiso de seguridad.

## Consecuencias
- Un permiso por ruta real, sin casos especiales para `me` ni para documentos.
- La comparación es interna a ms-security; ms-clasificator no cambia (plan, 7.1). Solo cambian los datos de permisos, que migra el script.
- Un permiso faltante después de la migración se ve como `403` en ms-clasificator: la migración se concilia con Atlas antes del despliegue.
