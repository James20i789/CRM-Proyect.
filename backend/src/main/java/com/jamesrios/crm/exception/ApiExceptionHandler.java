package com.jamesrios.crm.exception;

import com.jamesrios.crm.dto.response.ApiErrorResponseDTO;
import com.jamesrios.crm.dto.response.ApiErrorResponseDTO.ErrorCampo;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.ErrorResponse;
import java.util.ArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    ResponseEntity<ApiErrorResponseDTO> autenticacion(Exception ex, HttpServletRequest req) {
        var respuesta = error(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Credenciales inválidas o sesión caducada.", List.of(), req, ex);
        return ResponseEntity.status(401).headers(respuesta.getHeaders()).header("WWW-Authenticate", "Bearer").body(respuesta.getBody());
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<ApiErrorResponseDTO> acceso(Exception ex, HttpServletRequest req) {
        return error(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", "El rol no tiene permiso para esta operación.", List.of(), req, ex);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiErrorResponseDTO> validacion(MethodArgumentNotValidException ex, HttpServletRequest req) {
        List<ErrorCampo> campos = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ErrorCampo(error.getField(), error.getDefaultMessage())).toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los campos indicados.", campos, req, ex);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiErrorResponseDTO> parametros(HandlerMethodValidationException ex, HttpServletRequest req) {
        List<ErrorCampo> campos = new ArrayList<>();
        for (var resultado : ex.getParameterValidationResults()) {
            if (resultado instanceof ParameterErrors errores) {
                errores.getFieldErrors().forEach(e -> campos.add(new ErrorCampo(e.getField(), e.getDefaultMessage())));
            } else {
                String nombre = resultado.getMethodParameter().getParameterName();
                resultado.getResolvableErrors().forEach(e -> campos.add(new ErrorCampo(nombre, e.getDefaultMessage())));
            }
        }
        return error(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los parámetros indicados.", campos, req, ex);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiErrorResponseDTO> tipo(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        return error(HttpStatus.BAD_REQUEST, "TIPO_INVALIDO", "El parámetro tiene un formato inválido.",
                List.of(new ErrorCampo(ex.getName(), "Tipo incorrecto")), req, ex);
    }

    @ExceptionHandler(RecursoAusenteException.class)
    ResponseEntity<ApiErrorResponseDTO> recurso(RecursoAusenteException ex, HttpServletRequest req) {
        return error(HttpStatus.NOT_FOUND, "RECURSO_AUSENTE", ex.getMessage(), List.of(), req, ex);
    }

    @ExceptionHandler(ConflictoNegocioException.class)
    ResponseEntity<ApiErrorResponseDTO> conflicto(ConflictoNegocioException ex, HttpServletRequest req) {
        return error(HttpStatus.CONFLICT, ex.getCodigo(), ex.getMessage(), List.of(), req, ex);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiErrorResponseDTO> json(HttpMessageNotReadableException ex, HttpServletRequest req) {
        return error(HttpStatus.BAD_REQUEST, "JSON_INVALIDO", "Revise el formato, los campos y los tipos del JSON.",
                List.of(), req, ex);
    }

    @ExceptionHandler(ConfiguracionAusenteException.class)
    ResponseEntity<ApiErrorResponseDTO> ausente(ConfiguracionAusenteException ex, HttpServletRequest req) {
        return error(HttpStatus.NOT_FOUND, "CONFIGURACION_AUSENTE", ex.getMessage(), List.of(), req, ex);
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class, IdentidadNoDisponibleException.class})
    ResponseEntity<ApiErrorResponseDTO> oracle(Exception ex, HttpServletRequest req) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "ORACLE_NO_DISPONIBLE",
                "No se pudo consultar Oracle.", List.of(), req, ex);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiErrorResponseDTO> integridad(DataIntegrityViolationException ex, HttpServletRequest req) {
        for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql) {
                if (sql.getErrorCode() == 1) {
                    return error(HttpStatus.CONFLICT, "DUPLICADO", "El registro ya existe.", List.of(), req, ex);
                }
                if (sql.getErrorCode() == 1438) {
                    return error(HttpStatus.CONFLICT, "LIMITE_NUMERICO", "El acumulado excede el rango permitido.",
                            List.of(), req, ex);
                }
                if (sql.getErrorCode() == 2292) {
                    return error(HttpStatus.CONFLICT, "RECURSO_EN_USO", "Existen registros dependientes.",
                            List.of(), req, ex);
                }
                if (sql.getErrorCode() == 2291) {
                    return error(HttpStatus.CONFLICT, "REFERENCIA_INVALIDA", "La referencia ya no existe.",
                            List.of(), req, ex);
                }
            }
        }
        return inesperado(ex, req);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiErrorResponseDTO> inesperado(Exception ex, HttpServletRequest req) {
        if (ex instanceof ErrorResponse errorHttp) {
            var status = HttpStatus.valueOf(errorHttp.getStatusCode().value());
            var resultado = error(status, "HTTP_" + status.value(), status.getReasonPhrase(), List.of(), req, ex);
            return ResponseEntity.status(status).headers(errorHttp.getHeaders())
                    .headers(resultado.getHeaders()).body(resultado.getBody());
        }
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", "Ocurrió un error interno.",
                List.of(), req, ex);
    }

    private ResponseEntity<ApiErrorResponseDTO> error(HttpStatus status, String codigo, String mensaje,
            List<ErrorCampo> campos, HttpServletRequest req, Exception ex) {
        String traceId = MDC.get("traceId");
        String ruta = req.getRequestURI();
        var evento = status.is5xxServerError() ? LOG.atError() : LOG.atWarn();
        evento.addKeyValue("capa", "excepcion").addKeyValue("codigo", codigo)
                .addKeyValue("ruta", ruta).addKeyValue("status", status.value());
        if (status == HttpStatus.INTERNAL_SERVER_ERROR) {
            evento.setCause(ex);
        }
        evento.log("Petición rechazada");
        var cuerpo = new ApiErrorResponseDTO(codigo, mensaje, campos, ruta, Instant.now(), traceId);
        return ResponseEntity.status(status).header("X-Trace-Id", traceId).body(cuerpo);
    }
}
