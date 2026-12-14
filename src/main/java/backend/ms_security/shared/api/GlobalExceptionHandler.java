package backend.ms_security.shared.api;

import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.shared.domain.exception.UnauthorizedException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce las excepciones de dominio a HTTP, con el mismo cuerpo ApiResponse de siempre
 * ({success:false, message, timestamp}).
 * Un error inesperado responde 500 con ApiResponse y un mensaje genérico, sin detalles internos; el detalle va al log
 * (D-10). Los errores propios de Spring (405, 415, 404 de ruta, 413, 400 de parámetros) conservan su código.
 * No aplica a SecurityInterceptor, que responde antes de llegar al controlador.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    static final String UNEXPECTED = "Ocurrió un error inesperado. Intenta de nuevo más tarde.";

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> notFound(NotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiResponse<Void>> conflict(ConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(e.getMessage()));
    }

    /** Un servicio externo no respondió (ADR-007). */
    @ExceptionHandler(ExternalServiceException.class)
    public ResponseEntity<ApiResponse<Void>> externalService(ExternalServiceException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ApiResponse.error(e.getMessage()));
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> unauthorized(UnauthorizedException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error(e.getMessage()));
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiResponse<Void>> invalidRequest(InvalidRequestException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(e.getMessage()));
    }

    /** Sin cuerpo o con JSON que no se puede leer: 400 con ApiResponse en lugar del cuerpo de Spring (ADR-019). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> unreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error("El cuerpo de la petición no es válido"));
    }

    /**
     * D-10: cualquier otro error. Los de Spring que ya traen su código (ErrorResponse, TypeMismatchException o
     * @ResponseStatus) se relanzan para que Spring responda como siempre; el resto es un 500 con mensaje genérico.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpected(Exception e) throws Exception {
        if (e instanceof ErrorResponse || e instanceof TypeMismatchException
                || AnnotatedElementUtils.hasAnnotation(e.getClass(), ResponseStatus.class)) {
            throw e;
        }
        log.error("Error inesperado", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResponse.error(UNEXPECTED));
    }
}
