package com.jamesrios.crm.exception;

import com.jamesrios.crm.dto.response.ApiErrorResponseDTO;
import com.jamesrios.crm.dto.response.ApiErrorResponseDTO.ErrorCampo;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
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

@RestControllerAdvice(basePackages = "com.jamesrios.crm.controller")
public class ApiExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiErrorResponseDTO> validacion(MethodArgumentNotValidException ex, HttpServletRequest req) {
        List<ErrorCampo> campos = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ErrorCampo(error.getField(), error.getDefaultMessage())).toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los campos indicados.", campos, req, ex);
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

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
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
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", "Ocurrió un error interno.",
                List.of(), req, ex);
    }

    private ResponseEntity<ApiErrorResponseDTO> error(HttpStatus status, String codigo, String mensaje,
            List<ErrorCampo> campos, HttpServletRequest req, Exception ex) {
        String traceId = UUID.randomUUID().toString();
        String ruta = req.getRequestURI();
        if (status == HttpStatus.INTERNAL_SERVER_ERROR) {
            LOG.error("traceId={} codigo={} ruta={}", traceId, codigo, ruta, ex);
        } else {
            LOG.warn("traceId={} codigo={} ruta={} status={}", traceId, codigo, ruta, status.value());
        }
        var cuerpo = new ApiErrorResponseDTO(codigo, mensaje, campos, ruta, Instant.now(), traceId);
        return ResponseEntity.status(status).header("X-Trace-Id", traceId).body(cuerpo);
    }
}
