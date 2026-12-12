package com.jamesrios.crm.repository;

import com.jamesrios.crm.dto.request.AjusteStockRequestDTO;
import com.jamesrios.crm.dto.request.consulta.PaginaRequestDTO;
import com.jamesrios.crm.dto.response.AjusteStockResponseDTO;
import com.jamesrios.crm.dto.response.UsuarioResponseDTO;
import com.jamesrios.crm.dto.response.consulta.PaginaResponseDTO;
import com.jamesrios.crm.entity.TipoAjuste;
import com.jamesrios.crm.repository.pos.InsertOracle;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Repository
public class AjusteStockRepository {
    private static final String SELECT = """
            select ID, PRODUCTO_ID, TIPO, CANTIDAD, STOCK_ANTERIOR, STOCK_POSTERIOR,
                   MOTIVO, CREADO_POR, FECHA_CREACION from AJUSTE_STOCK
            """;
    private final JdbcTemplate jdbc;
    private final InsertOracle identidad;

    public AjusteStockRepository(JdbcTemplate jdbc, InsertOracle identidad) {
        this.jdbc = jdbc;
        this.identidad = identidad;
    }

    public AjusteStockResponseDTO registrar(long productoId, AjusteStockRequestDTO datos,
            BigDecimal anterior, BigDecimal posterior, UsuarioResponseDTO cuenta) {
        long id = identidad.insertar("""
                insert into AJUSTE_STOCK (PRODUCTO_ID, TIPO, CANTIDAD, STOCK_ANTERIOR,
                    STOCK_POSTERIOR, MOTIVO, USUARIO_ID, CREADO_POR)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, productoId, datos.tipo().name(), datos.cantidad(), anterior, posterior,
                datos.motivo().strip(), cuenta.id(), cuenta.usuario());
        return jdbc.queryForObject(SELECT + "where ID=?", this::fila, id);
    }

    public PaginaResponseDTO<AjusteStockResponseDTO> pagina(long productoId, PaginaRequestDTO pagina) {
        long total = jdbc.queryForObject(
                "select count(*) from AJUSTE_STOCK where PRODUCTO_ID=?", Long.class, productoId);
        var datos = jdbc.query(SELECT + """
                where PRODUCTO_ID=? order by ID desc offset ? rows fetch next ? rows only
                """, this::fila, productoId, pagina.inicio(), pagina.tamano());
        return PaginaResponseDTO.de(datos, pagina, total);
    }

    private AjusteStockResponseDTO fila(ResultSet r, int indice) throws SQLException {
        return new AjusteStockResponseDTO(
                r.getLong("ID"), r.getLong("PRODUCTO_ID"), TipoAjuste.valueOf(r.getString("TIPO")),
                r.getBigDecimal("CANTIDAD"), r.getBigDecimal("STOCK_ANTERIOR"),
                r.getBigDecimal("STOCK_POSTERIOR"), r.getString("MOTIVO"), r.getString("CREADO_POR"),
                r.getObject("FECHA_CREACION", LocalDateTime.class).toInstant(ZoneOffset.UTC));
    }
}
