package com.jamesrios.crm.service.pos;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jamesrios.crm.exception.*;
import com.jamesrios.crm.repository.NegocioConfigRepository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.*;
import java.util.HexFormat;
import java.util.function.Supplier;

@Service
public class ComandoPosService {
    private final NegocioConfigRepository negocios;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ComandoPosService(
            NegocioConfigRepository negocios, JdbcTemplate jdbc, ObjectMapper json) {
        this.negocios = negocios;
        this.jdbc = jdbc;
        this.json = json;
    }

    // Una sola caja por negocio. La fila estable también serializa aperturas y reintentos
    // simultáneos.
    @Transactional
    public <T> T ejecutar(
            String clave,
            String operacion,
            Object entrada,
            int estado,
            Class<T> tipo,
            Supplier<T> accion) {
        negocios.bloquear(1).orElseThrow(ConfiguracionAusenteException::new);
        try {
            String huella =
                    HexFormat.of()
                            .formatHex(
                                    MessageDigest.getInstance("SHA-256")
                                            .digest(json.writeValueAsBytes(entrada)));
            var previos =
                    jdbc.query(
                            "select OPERACION,HUELLA,RESPUESTA from SOLICITUD_POS where CLAVE=?",
                            (r, i) -> new Registro(r.getString(1), r.getString(2), r.getString(3)),
                            clave);
            if (!previos.isEmpty()) {
                var previo = previos.getFirst();
                if (!previo.operacion().equals(operacion) || !previo.huella().equals(huella)) {
                    throw new ConflictoNegocioException(
                            "CLAVE_REUTILIZADA", "La clave identifica otra solicitud.");
                }
                return json.readValue(previo.respuesta(), tipo);
            }
            T respuesta = accion.get();
            String contenido = json.writeValueAsString(respuesta);
            jdbc.update(
                    conexion -> {
                        var sql =
                                conexion.prepareStatement(
                                        """
                                        insert into SOLICITUD_POS (CLAVE,OPERACION,HUELLA,CODIGO_HTTP,RESPUESTA) values (?,?,?,?,?)
                                        """);
                        sql.setString(1, clave);
                        sql.setString(2, operacion);
                        sql.setString(3, huella);
                        sql.setInt(4, estado);
                        sql.setCharacterStream(
                                5, new java.io.StringReader(contenido), contenido.length());
                        return sql;
                    });
            return respuesta;
        } catch (NoSuchAlgorithmException | JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo procesar la idempotencia del POS.", ex);
        }
    }

    private record Registro(String operacion, String huella, String respuesta) {}
}
