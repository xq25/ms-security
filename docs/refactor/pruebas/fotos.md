# Pruebas: fotos (F-1)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-fotos`
- **Entorno:** ms-security en local contra `ms-security-refactor` ([ADR-017](../../adr/ADR-017-base-de-datos-del-refactor.md)); las fotos se guardan en `uploads/photos` (`app.storage.location`). El volumen de Docker (`ms_security_photos`) queda para cuando se pruebe con Docker.
- **Usuario:** `prueba-fotos@example.com` (`Patient`), registrado para la prueba. Los tokens de los usuarios anteriores ya habían vencido (duran una hora) y el login pide captcha.

## F-1: subir, servir y borrar — OK en local

| Paso | Resultado |
|---|---|
| `POST /api/photos/upload` (PNG de 1×1) | 200 `{"url": "http://localhost:8080/photos/{uuid}.png"}` (sin `ApiResponse`: es el contrato que usa el front) |
| El archivo en disco | Existe, con el mismo contenido |
| `GET` de la URL **sin token** | 200 `image/png`, mismos bytes. Las fotos son públicas: `/photos/**` no pasa por el interceptor; el nombre es un UUID |
| `GET /photos/no-existe.png` | 404 |
| Salir de la carpeta: `/photos/..%2F..%2Fpom.xml`, `/photos/%2e%2e/%2e%2e/pom.xml`, `/photos/..%5C..%5Cpom.xml` | 400; no devuelve archivos de fuera |
| `POST /api/photos/upload` con un token inválido | 401 |
| Poner la foto en el perfil y `DELETE /api/photos/delete?url=…` | 200 "Foto eliminada correctamente"; el archivo se borra y la URL responde 404 |
| `DELETE` de una foto propia que **no** está en su perfil | 404 "Foto no encontrada"; el archivo queda en disco (B-10) |
