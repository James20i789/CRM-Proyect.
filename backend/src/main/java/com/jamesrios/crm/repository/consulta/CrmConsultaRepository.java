package com.jamesrios.crm.repository.consulta;

import com.jamesrios.crm.dto.request.consulta.CrmFiltroRequestDTO;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.exception.RecursoAusenteException;

import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;

@Repository
public class CrmConsultaRepository {
    private static final String BASE = "with " + SqlConsulta.RFM;
    private final NamedParameterJdbcTemplate jdbc;

    public CrmConsultaRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instante(ResultSet r, String col) throws SQLException {
        LocalDateTime fecha = r.getObject(col, LocalDateTime.class);
        return fecha == null ? null : fecha.toInstant(ZoneOffset.UTC);
    }

    public PaginaResponseDTO<ClienteDirectorioDTO> directorio(ContextoConsulta ctx, CrmFiltroRequestDTO filtro,
            Alerta alerta, com.jamesrios.crm.dto.request.consulta.PaginaRequestDTO pagina) {
        var args = ctx.parametros().addValue("mes", ctx.corte().getMonthValue())
                .addValue("inicio", pagina.inicio()).addValue("tamano", pagina.tamano());
        String condiciones = SqlConsulta.filtroCrm(filtro, args);
        if (alerta == Alerta.EN_RIESGO) condiciones += " and r.SEGMENTO='EN_RIESGO'";
        if (alerta == Alerta.CUMPLEANOS) condiciones += " and extract(month from r.CUMPLEANOS)=:mes";
        long total = jdbc.queryForObject(BASE + "select count(*) from rfm r" + condiciones, args, Long.class);
        var filas = jdbc.query(BASE + "select r.*, c.DIRECCION,c.PREFERENCIAS from rfm r join CLIENTE c on c.ID=r.ID"
                + condiciones + SqlConsulta.ordenCrm(filtro) + " offset :inicio rows fetch next :tamano rows only", args,
                (r, i) -> new ClienteDirectorioDTO(r.getLong("ID"), r.getString("NOMBRE"), r.getString("TELEFONO"),
                    r.getString("DOCUMENTO"), r.getObject("CUMPLEANOS", LocalDate.class), r.getString("DIRECCION"),
                    r.getString("PREFERENCIAS"), true, Segmento.valueOf(r.getString("SEGMENTO"))));
        return PaginaResponseDTO.de(filas, pagina, total);
    }

    public SegmentacionResponseDTO segmentos(ContextoConsulta ctx, CrmFiltroRequestDTO f) {
        var args = ctx.parametros();
        var filas =
                jdbc.query(
                        BASE
                                + "select r.* from rfm r"
                                + SqlConsulta.filtroCrm(f, args)
                                + SqlConsulta.ordenCrm(f),
                        args,
                        (r, i) ->
                                new SegmentoClienteResponseDTO(
                                        r.getLong("ID"),
                                        r.getString("NOMBRE"),
                                        r.getString("TELEFONO"),
                                        Segmento.valueOf(r.getString("SEGMENTO")),
                                        r.getObject("RECENCIA", Long.class),
                                        r.getLong("COMPRAS_VENTANA"),
                                        r.getBigDecimal("GASTO_VENTANA")));
        return new SegmentacionResponseDTO(ctx.corte(), ctx.moneda(), filas);
    }

    public AlertasCrmResponseDTO alertas(
            ContextoConsulta ctx, CrmFiltroRequestDTO f, Alerta tipo, int mes) {
        var args = ctx.parametros().addValue("mes", mes);
        String filtro = SqlConsulta.filtroCrm(f, args);
        if (tipo != null) {
            filtro += " and r.TIPO=:tipo";
            args.addValue("tipo", tipo.name());
        }
        var filas =
                jdbc.query(
                        BASE
                                + """
, alertas as (
   select r.*, 'EN_RIESGO' TIPO from rfm r where r.SEGMENTO='EN_RIESGO'
   union all
   select r.*, 'CUMPLEANOS' TIPO from rfm r where extract(month from r.CUMPLEANOS)=:mes
) select r.ID,r.NOMBRE,r.TELEFONO,r.CUMPLEANOS,r.SEGMENTO,r.TIPO from alertas r
"""
                                + filtro
                                + SqlConsulta.ordenCrm(f)
                                + ", r.TIPO",
                        args,
                        (r, i) ->
                                new AlertaClienteResponseDTO(
                                        r.getLong("ID"),
                                        r.getString("NOMBRE"),
                                        r.getString("TELEFONO"),
                                        r.getObject("CUMPLEANOS", LocalDate.class),
                                        Segmento.valueOf(r.getString("SEGMENTO")),
                                        Alerta.valueOf(r.getString("TIPO"))));
        return new AlertasCrmResponseDTO(ctx.corte(), mes, filas);
    }

    public KpiCrmResponseDTO kpis(ContextoConsulta ctx, CrmFiltroRequestDTO f) {
        var args = ctx.parametros();
        String sql =
                BASE
                        + """
select r.SEGMENTO,count(*) CLIENTES,count(case when r.COMPRAS>0 then 1 end) CON_COMPRAS,
       nvl(sum(r.COMPRAS),0) COMPRAS,nvl(sum(r.GASTO),0) GASTO,
       nvl(round(sum(r.GASTO)/nullif(sum(r.COMPRAS),0),2),0) PROMEDIO
from rfm r
"""
                        + SqlConsulta.filtroCrm(f, args)
                        + " group by rollup(r.SEGMENTO)";
        return jdbc.query(
                sql,
                args,
                r -> {
                    var segmentos = new EnumMap<Segmento, Long>(Segmento.class);
                    for (Segmento s : Segmento.values()) segmentos.put(s, 0L);
                    long clientes = 0, conCompras = 0, compras = 0;
                    var gasto = java.math.BigDecimal.ZERO;
                    var promedio = java.math.BigDecimal.ZERO;
                    while (r.next()) {
                        String segmento = r.getString("SEGMENTO");
                        if (segmento == null) {
                            clientes = r.getLong("CLIENTES");
                            conCompras = r.getLong("CON_COMPRAS");
                            compras = r.getLong("COMPRAS");
                            gasto = r.getBigDecimal("GASTO");
                            promedio = r.getBigDecimal("PROMEDIO");
                        } else segmentos.put(Segmento.valueOf(segmento), r.getLong("CLIENTES"));
                    }
                    return new KpiCrmResponseDTO(
                            ctx.corte(),
                            ctx.moneda(),
                            clientes,
                            conCompras,
                            clientes - conCompras,
                            compras,
                            gasto,
                            promedio,
                            segmentos);
                });
    }

    public Perfil360ResponseDTO perfil(ContextoConsulta ctx, long id) {
        var args = ctx.parametros().addValue("id", id);
        var compras = historial(args);
        var productos =
                ConsumoProductos.obtener(
                        jdbc,
                        "with "
                                + SqlConsulta.VIGENTES
                                + ", ventas_consulta as (select ID from vigentes where"
                                + " CLIENTE_ID=:id) ",
                        args);
        String sql =
                BASE
                        + """
select r.*, c.DIRECCION,c.PREFERENCIAS,nvl(round(r.GASTO/nullif(r.COMPRAS,0),2),0) PROMEDIO,
       round((cast(r.ULTIMA as date)-cast(r.PRIMERA as date))/nullif(r.COMPRAS-1,0),2) INTERVALO,
       (select nvl(sum(m.PUNTOS),0) from MOV_PUNTOS m where m.CLIENTE_ID=r.ID and m.FECHA<:finCorte) SALDO
from rfm r join CLIENTE c on c.ID=r.ID where r.ID=:id and r.ACTIVO=1
""";
        var filas =
                jdbc.query(
                        sql,
                        args,
                        (r, i) ->
                                new Perfil360ResponseDTO(
                                        id,
                                        r.getString("NOMBRE"),
                                        r.getString("TELEFONO"),
                                        r.getString("DOCUMENTO"),
                                        r.getObject("CUMPLEANOS", LocalDate.class),
                                        r.getString("DIRECCION"),
                                        r.getString("PREFERENCIAS"),
                                        ctx.corte(),
                                        ctx.moneda(),
                                        Segmento.valueOf(r.getString("SEGMENTO")),
                                        r.getLong("COMPRAS"),
                                        r.getBigDecimal("GASTO"),
                                        r.getBigDecimal("PROMEDIO"),
                                        instante(r, "ULTIMA"),
                                        r.getBigDecimal("INTERVALO"),
                                        r.getObject("RECENCIA", Long.class),
                                        r.getLong("COMPRAS_VENTANA"),
                                        r.getBigDecimal("GASTO_VENTANA"),
                                        r.getLong("SALDO"),
                                        compras,
                                        productos));
        return filas.stream()
                .findFirst()
                .orElseThrow(() -> new RecursoAusenteException("cliente", id));
    }

    private List<CompraCrmResponseDTO> historial(MapSqlParameterSource args) {
        return jdbc.query(
                "with "
                        + SqlConsulta.VIGENTES
                        + """
                          select v.PEDIDO_ID,v.TICKET,v.FECHA_COBRO,p.CANAL,v.TOTAL from vigentes v
                          join PEDIDO p on p.ID=v.PEDIDO_ID where v.CLIENTE_ID=:id
                          order by v.FECHA_COBRO desc,v.ID desc
                          """,
                args,
                (r, i) ->
                        new CompraCrmResponseDTO(
                                r.getLong("PEDIDO_ID"),
                                r.getString("TICKET"),
                                instante(r, "FECHA_COBRO"),
                                r.getString("CANAL"),
                                r.getBigDecimal("TOTAL")));
    }
}
