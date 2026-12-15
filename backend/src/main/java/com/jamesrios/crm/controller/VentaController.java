package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.pos.*;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.service.AuthService;
import com.jamesrios.crm.service.ConsultaEmpresarialService;
import com.jamesrios.crm.service.pos.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ventas")
@Tag(name = "Ventas")
public class VentaController {
    private final VentaService ventas;
    private final ConsultaVentaService consulta;
    private final ComandoPosService comandos;
    private final ConsultaEmpresarialService consultas;
    private final AuthService auth;

    public VentaController(
            VentaService ventas,
            ConsultaVentaService consulta,
            ComandoPosService comandos,
            ConsultaEmpresarialService consultas,
            AuthService auth) {
        this.auth = auth;
        this.consultas = consultas;
        this.ventas = ventas;
        this.consulta = consulta;
        this.comandos = comandos;
    }

    @GetMapping
    public PaginaResponseDTO<VentaResponseDTO> listar(
            @Valid @ParameterObject @ModelAttribute VentaFiltroRequestDTO filtro,
            @Valid @ParameterObject @ModelAttribute PaginaRequestDTO pagina) {
        return consultas.ventas(filtro, pagina);
    }

    @GetMapping("/{id}")
    public VentaResponseDTO consultar(@PathVariable @Positive long id) {
        return consulta.consultar(id);
    }

    @GetMapping("/confirmacion")
    @Operation(summary = "Consultar el registro de una venta propia sin volver a cobrar")
    @PostAuthorize(
            "!hasRole('MESERO_VENDEDOR') or !returnObject.registrada()"
                    + " or returnObject.venta().modalidad().name() == 'AL_ENTREGAR'")
    public ConfirmacionVentaResponseDTO confirmacion(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave) {
        return comandos.confirmacionVenta(clave, auth.cuenta(jwt).id());
    }

    @PostMapping
    @Operation(summary = "Registrar una venta o un pedido con control de cambios del ticket",
            description = "Con condiciones, envíe cajaId y referencia en cada línea. Incluya en "
                    + "referencia.modificadores el ID y nombre elegidos o una lista vacía en cada línea. "
                    + "Si cambian artículos, modificadores o importes, devuelve 409 sin registrar la operación. "
                    + "Los clientes anteriores pueden omitir las referencias de modificadores en todo el ticket.")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(
            "!hasRole('MESERO_VENDEDOR') or (#dto.cabecera().modalidad().name() == 'AL_ENTREGAR'"
                    + " and #dto.pagos().isEmpty())")
    public VentaResponseDTO registrar(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                ComandoPosService.registroVenta(auth.cuenta(jwt).id()),
                dto,
                201,
                VentaResponseDTO.class,
                () -> ventas.registrar(dto));
    }

    @GetMapping("/cobros/confirmacion")
    @Operation(summary = "Recuperar el comprobante original de un cobro al entregar de la propia cuenta",
            description = "Consulta la clave de POST /ventas/{id}/cobro. Un resultado negativo no autoriza "
                    + "otro cobro. Revise el pedido y la caja antes de reenviar los mismos pagos con la misma clave.")
    public ConfirmacionVentaResponseDTO confirmacionCobro(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave) {
        return comandos.confirmacionCobro(clave, auth.cuenta(jwt).id());
    }

    @PostMapping("/{id}/cobro")
    public VentaResponseDTO cobrar(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaCobroRequestDTO dto) {
        return comandos.ejecutarCobro(
                clave, auth.cuenta(jwt).id(), id, dto, () -> ventas.cobrar(id, dto));
    }

    // Estado y anulación conservan el ID del pedido en la operación y la cuenta en la huella.
    private record AccionPedido(long usuarioId, Object datos) {}

    @PatchMapping("/{id}/estado")
    public VentaResponseDTO avanzar(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaEstadoRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "ESTADO/" + id,
                new AccionPedido(auth.cuenta(jwt).id(), dto),
                200,
                VentaResponseDTO.class,
                () -> ventas.avanzar(id, dto));
    }

    @PostMapping("/{id}/anulacion")
    @Operation(summary = "Anular el pedido o revertir su cobro",
            description = "Envíe estadoCobroEsperado y estadoServicioEsperado tal como se mostraron "
                    + "al operador. Omitir ambos conserva la anulación sin comprobación de estados. "
                    + "Un par incompleto o inválido devuelve 400 VALIDACION. Si el estado cambió, "
                    + "la API devuelve 409 ESTADO_PEDIDO_MODIFICADO sin anular. Consulte el pedido "
                    + "y solicite otra confirmación antes de enviar una nueva solicitud.")
    public VentaResponseDTO anular(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody VentaAnulacionRequestDTO dto) {
        return comandos.ejecutar(
                clave,
                "ANULACION/" + id,
                new AccionPedido(auth.cuenta(jwt).id(), dto),
                200,
                VentaResponseDTO.class,
                () -> ventas.anular(id, dto));
    }
}
