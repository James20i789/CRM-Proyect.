package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.AjusteStockRequestDTO;
import com.jamesrios.crm.dto.request.consulta.PaginaRequestDTO;
import com.jamesrios.crm.dto.response.*;
import com.jamesrios.crm.service.AjusteStockService;
import com.jamesrios.crm.service.AuthService;
import com.jamesrios.crm.service.pos.ComandoPosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/productos")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Inventario")
public class AjusteStockController {
    private final AjusteStockService ajustes;
    private final ComandoPosService comandos;
    private final AuthService auth;

    public AjusteStockController(AjusteStockService ajustes, ComandoPosService comandos, AuthService auth) {
        this.ajustes = ajustes;
        this.comandos = comandos;
        this.auth = auth;
    }

    private record Solicitud(long productoId, AjusteStockRequestDTO datos) {}

    @GetMapping("/{id}/ajustes")
    @Operation(summary = "Consultar stock físico, reservas, disponible e historial de ajustes manuales")
    public InventarioResponseDTO consultar(@PathVariable @Positive long id,
            @Valid @ModelAttribute @ParameterObject PaginaRequestDTO pagina) {
        return ajustes.consultar(id, pagina);
    }

    @PostMapping("/{id}/ajustes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar una entrada o salida justificada sin consumir reservas")
    public AjusteStockResponseDTO registrar(@PathVariable @Positive long id,
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave,
            @Valid @RequestBody AjusteStockRequestDTO dto) {
        var cuenta = auth.cuenta(jwt);
        return comandos.ejecutar(clave, ComandoPosService.ajusteStock(cuenta.id()),
                new Solicitud(id, dto), 201, AjusteStockResponseDTO.class,
                () -> ajustes.registrar(id, dto, cuenta));
    }

    @GetMapping("/ajustes/confirmacion")
    @Operation(summary = "Verificar un ajuste propio sin volver a aplicarlo")
    public ConfirmacionAjusteResponseDTO confirmar(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String clave) {
        return comandos.confirmacionAjuste(clave, auth.cuenta(jwt).id());
    }
}
