package pe.altoke.compras;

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
public class CompraController {
    private final CompraService compras;

    public CompraController(CompraService compras) {
        this.compras = compras;
    }

    @GetMapping
    public List<Map<String, Object>> listar(@RequestParam(defaultValue = "1000") int limite) {
        return compras.listar(limite);
    }

    @GetMapping("/{id}")
    public Map<String, Object> obtener(@PathVariable long id) {
        return compras.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> crear(@Valid @RequestBody CompraService.NuevaCompra datos, @AuthenticationPrincipal UsuarioActual yo) {
        return compras.crear(datos, yo);
    }

    @PostMapping("/{id}/recibir")
    public Map<String, Object> recibir(@PathVariable long id, @AuthenticationPrincipal UsuarioActual yo) {
        return compras.recibir(id, yo);
    }

    @PostMapping("/{id}/anular")
    public Map<String, Object> anular(@PathVariable long id) {
        return compras.anular(id);
    }
}
