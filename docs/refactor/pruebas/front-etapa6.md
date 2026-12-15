# Pruebas: el front sobre Docker (etapa 6)

- **Fecha:** 2026-12-14
- **Rama:** `test/pruebas-front-etapa6`
- **Entorno:** el mismo de [etapa6-docker](etapa6-docker.md), con el front servido por nginx en `http://localhost`. Las recorrió el usuario en Chrome; los pasos son los de la lista "pruebas desde el front" (1 a 9).

## Resultados

| Paso | Qué se probó | Resultado |
|---|---|---|
| 1 | Registro con paciente (F-6, Z-23): normal, correo o documento repetido, formulario vacío | OK |
| 2 | Login y 2FA (A-3, F-1, F-8, F-13, Z-19): clave equivocada, código equivocado, vencido o agotado, 7 logins seguidos | OK. Una vez el formulario del 2FA no cargó por un error de *chunk*: coincidió con una reconstrucción de nginx durante la prueba (el `index.html` viejo pedía archivos que ya no existían). No es del código |
| 3 | Recuperar contraseña (Z-20, A-8, A-23, F-3, F-9) | El enlace abre la pantalla, la clave cambia y el enlace usado da "Enlace expirado" (en el log: `get-temporal-session` 200 y luego 401 "ya utilizado"). **Falla** pedir otro enlace: el reintento no sale del navegador (un solo `POST reset-password` en el log de nginx) |
| 4 | Perfil y sesión (F-3, F-12, F-5 de fotos) | OK, salvo la foto: tras "quitar", ir a otro panel y volver, el formulario ya no la muestra pero el avatar de la cabecera sí. Propuesta del usuario: subir o quitar la foto guarda el perfil de inmediato |
| 5 | Roles y permisos (F-11, Z-15, F-10, Z-12) | Roles OK. Permisos: `/api/x/?` responde 400 con el mensaje del formato, que es lo correcto desde ADR-013 (solo `{id}`); lo esperado en la lista era viejo. **Falla** el formulario: después de cualquier error el botón Crear queda bloqueado y hay que cancelar y volver a llenar. Pasa en todos los formularios genéricos |
| 6 | Usuarios (Z-21, Z-24, C-2, C-3) | OK |
| 7 | Pacientes y doctores como admin (F-7, Z-24) | OK. Mejora pedida: elegir el tipo de documento (CC o TI) en lugar de escribirlo |
| 8 | Navegación como doctor (Z-19, F-10, F-7) | OK |
| 9 | Paciente solo ve lo suyo (ADR-014 de ms-clasificator) | OK |

Los fallos de los pasos 3, 4 y 5 y la mejora del paso 7 son del front; se diagnostican en su repositorio.
