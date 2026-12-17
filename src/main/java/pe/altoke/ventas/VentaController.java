package pe.altoke.ventas;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.comun.Roles;

@RestController
@RequestMapping("/api/ventas")
@PreAuthorize(Roles.CAJA)
@Tag(name = "Ventas", description = "Registro, consulta y anulación de ventas")
public class VentaController {

    public record Anulacion(String motivo) {
    }

    private final VentaService ventas;

    public VentaController(VentaService ventas) {
        this.ventas = ventas;
    }

    @GetMapping
    @Operation(summary = "Listar ventas")
    public List<Map<String, Object>> listar(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta,
            @RequestParam(defaultValue = "1000") int limite) {
        return ventas.listar(estado, desde, hasta, limite);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener detalle de una venta")
    public Map<String, Object> obtener(@PathVariable long id) {
        return ventas.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar venta")
    public Map<String, Object> crear(@Valid @RequestBody VentaService.NuevaVenta datos, @AuthenticationPrincipal UsuarioActual yo) {
        return ventas.crear(datos, yo);
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize(Roles.JEFES)
    @Operation(summary = "Anular venta y revertir stock en kardex")
    public Map<String, Object> anular(@PathVariable long id, @RequestBody(required = false) Anulacion datos,
                                      @AuthenticationPrincipal UsuarioActual yo) {
        return ventas.anular(id, datos == null ? null : datos.motivo(), yo);
    }
}
