package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.dto.response.pos.VentaResponseDTO;
import com.jamesrios.crm.repository.consulta.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.time.LocalDate;

@Service
@Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
public class ConsultaEmpresarialService {
    private final ContextoConsultaRepository configuracion;
    private final CrmConsultaRepository crm;
    private final ReportesRepository reportes;
    private final ListadoVentasRepository ventas;

    public ConsultaEmpresarialService(
            ContextoConsultaRepository configuracion,
            CrmConsultaRepository crm,
            ReportesRepository reportes,
            ListadoVentasRepository ventas) {
        this.configuracion = configuracion;
        this.crm = crm;
        this.reportes = reportes;
        this.ventas = ventas;
    }

    public Perfil360ResponseDTO perfil(long id, LocalDate corte) {
        return crm.perfil(configuracion.obtener(corte), id);
    }

    public PaginaResponseDTO<ClienteDirectorioDTO> directorio(CrmFiltroRequestDTO f, Alerta alerta, PaginaRequestDTO pagina) {
        return crm.directorio(configuracion.obtener(f.corte()), f, alerta, pagina);
    }

    public SegmentacionResponseDTO segmentos(CrmFiltroRequestDTO f) {
        return crm.segmentos(configuracion.obtener(f.corte()), f);
    }

    public AlertasCrmResponseDTO alertas(CrmFiltroRequestDTO f, Alerta tipo, Integer mes) {
        var ctx = configuracion.obtener(f.corte());
        return crm.alertas(ctx, f, tipo, mes == null ? ctx.corte().getMonthValue() : mes);
    }

    public KpiCrmResponseDTO kpis(CrmFiltroRequestDTO f) {
        return crm.kpis(configuracion.obtener(f.corte()), f);
    }

    public ResumenVentasResponseDTO resumen(ReporteFiltroRequestDTO f, Agrupacion agrupacion) {
        return reportes.resumen(configuracion.obtener(f.corteSegmento()), f, agrupacion);
    }

    public TopProductosResponseDTO productos(ReporteFiltroRequestDTO f) {
        return reportes.productos(configuracion.obtener(f.corteSegmento()), f);
    }

    public MetodosPagoResponseDTO pagos(ReporteFiltroRequestDTO f) {
        return reportes.pagos(configuracion.obtener(f.corteSegmento()), f);
    }

    public StockBajoResponseDTO stock(StockFiltroRequestDTO f) {
        return reportes.stock(f);
    }

    public PaginaResponseDTO<VentaResponseDTO> ventas(VentaFiltroRequestDTO f, PaginaRequestDTO pagina) {
        return ventas.listar(configuracion.obtener(f.corteSegmento()), f, pagina);
    }
}
