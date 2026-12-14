package com.jamesrios.crm.service.pos;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jamesrios.crm.dto.request.pos.VentaCobroRequestDTO;
import com.jamesrios.crm.dto.response.AjusteStockResponseDTO;
import com.jamesrios.crm.dto.response.ConfirmacionAjusteResponseDTO;
import com.jamesrios.crm.dto.response.pos.ConfirmacionMovimientoResponseDTO;
import com.jamesrios.crm.dto.response.pos.ConfirmacionVentaResponseDTO;
import com.jamesrios.crm.dto.response.pos.MovimientoCajaResponseDTO;
import com.jamesrios.crm.dto.response.pos.VentaResponseDTO;
import com.jamesrios.crm.exception.*;
import com.jamesrios.crm.repository.NegocioConfigRepository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.*;
import java.util.HexFormat;
import java.util.Optional;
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

    // El UID de Oracle es estable al renovar el JWT. El nombre de usuario puede cambiar.
    public static String registroVenta(long usuarioId) {
        return "REGISTRAR/" + usuarioId;
    }

    private static String cobroPedido(long usuarioId) {
        return "COBRAR/" + usuarioId;
    }

    public static String movimientoManual(long usuarioId) {
        return "MANUAL/" + usuarioId;
    }

    public static String ajusteStock(long usuarioId) {
        return "AJUSTE/" + usuarioId;
    }

    @Transactional(readOnly = true)
    public ConfirmacionAjusteResponseDTO confirmacionAjuste(String clave, long usuarioId) {
        var registro = buscar(clave, ajusteStock(usuarioId));
        return new ConfirmacionAjusteResponseDTO(registro.isPresent(),
                registro.map(r -> leer(r, AjusteStockResponseDTO.class)).orElse(null));
    }

    @Transactional(readOnly = true)
    public ConfirmacionMovimientoResponseDTO confirmacionMovimiento(String clave, long usuarioId) {
        var registro = buscar(clave, movimientoManual(usuarioId));
        if (registro.isEmpty()) {
            return new ConfirmacionMovimientoResponseDTO(false, null);
        }
        return new ConfirmacionMovimientoResponseDTO(
                true, leer(registro.get(), MovimientoCajaResponseDTO.class));
    }

    @Transactional(readOnly = true)
    public ConfirmacionVentaResponseDTO confirmacionVenta(String clave, long usuarioId) {
        return confirmar(clave, registroVenta(usuarioId));
    }

    @Transactional(readOnly = true)
    public ConfirmacionVentaResponseDTO confirmacionCobro(String clave, long usuarioId) {
        return confirmar(clave, cobroPedido(usuarioId));
    }

    private ConfirmacionVentaResponseDTO confirmar(String clave, String operacion) {
        var registro = buscar(clave, operacion);
        if (registro.isEmpty()) {
            return new ConfirmacionVentaResponseDTO(false, null);
        }
        return new ConfirmacionVentaResponseDTO(true, leer(registro.get(), VentaResponseDTO.class));
    }

    private Optional<Registro> buscar(String clave, String operacion) {
        return buscar(clave, operacion, null);
    }

    private Optional<Registro> buscar(String clave, String operacion, String anterior) {
        return jdbc.query(
                        "select OPERACION,HUELLA,RESPUESTA from SOLICITUD_POS where CLAVE=?",
                        (fila, indice) -> {
                            String guardada = fila.getString("OPERACION");
                            boolean formatoAnterior = anterior != null && anterior.equals(guardada);
                            if (!operacion.equals(guardada) && !formatoAnterior) {
                                throw claveReutilizada();
                            }
                            return new Registro(formatoAnterior, fila.getString("HUELLA"), fila.getString("RESPUESTA"));
                        },
                        clave)
                .stream()
                .findFirst();
    }

    private ConflictoNegocioException claveReutilizada() {
        return new ConflictoNegocioException(
                "CLAVE_REUTILIZADA", "La clave identifica otra solicitud.");
    }

    private <T> T leer(Registro registro, Class<T> tipo) {
        try {
            return json.readValue(registro.respuesta(), tipo);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo recuperar la respuesta del POS.", ex);
        }
    }

    // En F16 la operación identificaba el pedido y la huella incluía la cuenta.
    // Solo el POST idéntico puede comprobar esa huella. El GET nunca admite el formato anterior.
    @Transactional
    public VentaResponseDTO ejecutarCobro(
            String clave, long usuarioId, long pedidoId, VentaCobroRequestDTO dto,
            Supplier<VentaResponseDTO> accion) {
        var actual = new Solicitud(cobroPedido(usuarioId), new Cobro(pedidoId, dto));
        var anterior = new Solicitud("COBRO/" + pedidoId, new CobroAnterior(usuarioId, dto));
        return ejecutar(clave, actual, anterior, 200, VentaResponseDTO.class, accion);
    }

    @Transactional
    public <T> T ejecutar(
            String clave,
            String operacion,
            Object entrada,
            int estado,
            Class<T> tipo,
            Supplier<T> accion) {
        return ejecutar(clave, new Solicitud(operacion, entrada), null, estado, tipo, accion);
    }

    // La fila estable del negocio serializa aperturas y reintentos simultáneos.
    private <T> T ejecutar(
            String clave, Solicitud actual, Solicitud anterior, int estado, Class<T> tipo, Supplier<T> accion) {
        negocios.bloquear(1).orElseThrow(ConfiguracionAusenteException::new);
        try {
            var previo = buscar(clave, actual.operacion(), anterior == null ? null : anterior.operacion());
            var solicitud = previo.filter(Registro::formatoAnterior).isPresent() ? anterior : actual;
            String huella =
                    HexFormat.of()
                            .formatHex(
                                    MessageDigest.getInstance("SHA-256")
                                            .digest(json.writeValueAsBytes(solicitud.entrada())));
            if (previo.isPresent()) {
                if (!previo.get().huella().equals(huella)) {
                    throw claveReutilizada();
                }
                return leer(previo.get(), tipo);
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
                        sql.setString(2, actual.operacion());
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

    private record Solicitud(String operacion, Object entrada) {}
    private record Cobro(long pedidoId, VentaCobroRequestDTO datos) {}
    private record CobroAnterior(long usuarioId, VentaCobroRequestDTO datos) {}
    private record Registro(boolean formatoAnterior, String huella, String respuesta) {}
}
