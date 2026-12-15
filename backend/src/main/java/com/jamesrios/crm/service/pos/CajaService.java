package com.jamesrios.crm.service.pos;

import com.jamesrios.crm.dto.request.pos.*;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.entity.pos.Caja;
import com.jamesrios.crm.entity.pos.TipoManual;
import com.jamesrios.crm.exception.*;
import com.jamesrios.crm.repository.pos.*;
import com.jamesrios.crm.service.NegocioConfigService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
public class CajaService {
    private final CajaRepository cajas;
    private final CajaLibroRepository libro;
    private final NegocioConfigService configuracion;

    public CajaService(
            CajaRepository cajas, CajaLibroRepository libro, NegocioConfigService configuracion) {
        this.configuracion = configuracion;
        this.cajas = cajas;
        this.libro = libro;
    }

    @Transactional
    public CajaResponseDTO abrir(CajaAperturaRequestDTO dto) {
        if (cajas.findByEstado("ABIERTA").isPresent()) {
            throw new ConflictoNegocioException("CAJA_YA_ABIERTA", "Ya existe una caja abierta.");
        }
        return respuesta(
                cajas.saveAndFlush(
                        new Caja(dto.montoInicial(), configuracion.consultar().moneda())));
    }

    @Transactional
    public MovimientoCajaResponseDTO manual(long id, MovimientoCajaRequestDTO dto) {
        Caja caja = bloquearAbierta(id);
        if (dto.tipo() == TipoManual.EGRESO) {
            BigDecimal disponible = efectivoDisponible(caja, libro.resumen(id));
            if (dto.importe().compareTo(disponible) > 0) {
                throw new ConflictoNegocioException(
                        "EFECTIVO_INSUFICIENTE", "El egreso supera el efectivo disponible en caja.");
            }
        }
        return libro.manual(id, dto.tipo(), dto.importe(), dto.motivo().strip());
    }

    private BigDecimal efectivoDisponible(Caja caja, CajaLibroRepository.ResumenLibro resumen) {
        return caja.getMontoInicial().add(resumen.netoEfectivo());
    }

    @Transactional
    public ArqueoResponseDTO cerrar(long id, CajaCierreRequestDTO dto) {
        Caja caja = bloquearAbierta(id);
        var resumen = libro.resumen(id);
        if (dto.revisionLibro() != resumen.revision()) {
            throw new ConflictoNegocioException(
                    "LIBRO_MODIFICADO",
                    "El libro de caja cambió. Revisa los movimientos y vuelve a contar el efectivo.");
        }
        if (libro.tienePendientes(id)) {
            throw new ConflictoNegocioException(
                    "PEDIDOS_PENDIENTES", "Resuelva los pedidos pendientes de cobro.");
        }
        BigDecimal esperado = efectivoDisponible(caja, resumen);
        if (esperado.signum() < 0) {
            throw new ConflictoNegocioException(
                    "EFECTIVO_ESPERADO_NEGATIVO",
                    "El efectivo esperado es negativo. Concilia los movimientos y vuelve a contar el efectivo.");
        }
        comprobarImporte(esperado);
        comprobarImporte(dto.contado().subtract(esperado));
        caja.cerrar(esperado, dto.contado());
        return new ArqueoResponseDTO(
                id, esperado, caja.getContado(), caja.getDiferencia(), caja.getCierre());
    }

    static void comprobarImporte(BigDecimal importe) {
        if (importe.abs().compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ConflictoNegocioException(
                    "IMPORTE_FUERA_DE_RANGO", "El importe excede el rango monetario.");
        }
    }

    public Caja bloquearAbierta(long id) {
        var caja = cajas.bloquear(id).orElseThrow(() -> new RecursoAusenteException("caja", id));
        caja.exigirAbierta();
        return caja;
    }

    public Caja actual() {
        return cajas.findByEstado("ABIERTA")
                .orElseThrow(
                        () ->
                                new ConflictoNegocioException(
                                        "CAJA_NO_ABIERTA", "Se requiere una caja abierta."));
    }

    public CajaResponseDTO abierta() {
        return respuesta(actual());
    }

    public CajaResponseDTO consultar(long id) {
        return respuesta(
                cajas.findById(id).orElseThrow(() -> new RecursoAusenteException("caja", id)));
    }

    public ListaCajaResponseDTO listar() {
        return new ListaCajaResponseDTO(
                cajas.findAllByOrderByIdDesc().stream().map(this::respuesta).toList());
    }

    public ListaMovimientoCajaResponseDTO movimientos(long id) {
        if (!cajas.existsById(id)) {
            throw new RecursoAusenteException("caja", id);
        }
        return new ListaMovimientoCajaResponseDTO(libro.movimientos(id));
    }

    private CajaResponseDTO respuesta(Caja c) {
        var resumen = c.getCierre() == null ? libro.resumen(c.getId()) : null;
        BigDecimal esperado = resumen == null ? c.getEsperado() : efectivoDisponible(c, resumen);
        return new CajaResponseDTO(
                c.getId(),
                c.getEstado(),
                c.getMoneda(),
                c.getApertura(),
                c.getCierre(),
                c.getMontoInicial(),
                esperado,
                c.getContado(),
                c.getDiferencia(),
                resumen == null ? null : resumen.revision());
    }
}
