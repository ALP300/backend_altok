package pe.altoke.ventas;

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
public class VentaController {

    public record Anulacion(String motivo) {
    }

    private final VentaService ventas;

    public VentaController(VentaService ventas) {
        this.ventas = ventas;
    }

    @GetMapping
    public List<Map<String, Object>> listar(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta,
            @RequestParam(defaultValue = "1000") int limite) {
        return ventas.listar(estado, desde, hasta, limite);
    }

    @GetMapping("/{id}")
    public Map<String, Object> obtener(@PathVariable long id) {
        return ventas.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> crear(@Valid @RequestBody VentaService.NuevaVenta datos, @AuthenticationPrincipal UsuarioActual yo) {
        return ventas.crear(datos, yo);
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize(Roles.JEFES)
    public Map<String, Object> anular(@PathVariable long id, @RequestBody(required = false) Anulacion datos,
                                      @AuthenticationPrincipal UsuarioActual yo) {
        return ventas.anular(id, datos == null ? null : datos.motivo(), yo);
    }
}
