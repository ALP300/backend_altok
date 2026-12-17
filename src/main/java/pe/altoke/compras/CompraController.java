package pe.altoke.compras;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.comun.Roles;

@RestController
@RequestMapping("/api/compras")
@PreAuthorize(Roles.ALMACEN)
@Tag(name = "Compras", description = "Registro, recepción y anulación de compras a proveedores")
public class CompraController {
    private final CompraService compras;

    public CompraController(CompraService compras) {
        this.compras = compras;
    }

    @GetMapping
    @Operation(summary = "Listar compras")
    public List<Map<String, Object>> listar(@RequestParam(defaultValue = "1000") int limite) {
        return compras.listar(limite);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener detalle de una compra")
    public Map<String, Object> obtener(@PathVariable long id) {
        return compras.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar compra")
    public Map<String, Object> crear(@Valid @RequestBody CompraService.NuevaCompra datos, @AuthenticationPrincipal UsuarioActual yo) {
        return compras.crear(datos, yo);
    }

    @PostMapping("/{id}/recibir")
    @Operation(summary = "Marcar compra como recibida e ingresar stock al kardex")
    public Map<String, Object> recibir(@PathVariable long id, @AuthenticationPrincipal UsuarioActual yo) {
        return compras.recibir(id, yo);
    }

    @PostMapping("/{id}/anular")
    @Operation(summary = "Anular compra pendiente")
    public Map<String, Object> anular(@PathVariable long id) {
        return compras.anular(id);
    }
}
