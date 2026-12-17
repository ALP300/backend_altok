package pe.altoke.inventario;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.comun.Roles;
import pe.altoke.comun.Tabla;

@RestController
@RequestMapping("/api/movimientos-inventario")
@PreAuthorize(Roles.ALMACEN)
@Tag(name = "Inventario (Kardex)", description = "Consulta y ajustes manuales de inventario")
public class InventarioController {

    public record Ajuste(
            @NotNull Long productoId,
            @NotNull @Pattern(regexp = "AJUSTE_POSITIVO|AJUSTE_NEGATIVO|MERMA|DEVOLUCION_PROVEEDOR|DEVOLUCION_CLIENTE",
                    message = "no es un tipo de ajuste permitido") String tipo,
            @NotNull @Positive Integer cantidad,
            @NotBlank String motivo) {
    }

    private final InventarioService inventario;
    private final Tabla tabla;
    private final JdbcClient db;

    public InventarioController(InventarioService inventario, Tabla tabla, JdbcClient db) {
        this.inventario = inventario;
        this.tabla = tabla;
        this.db = db;
    }

    @GetMapping
    @Operation(summary = "Listar movimientos de inventario")
    public List<Map<String, Object>> listar(
            @RequestParam(name = "producto_id", required = false) Long productoId,
            @RequestParam(required = false) String tipo,
            @RequestParam(defaultValue = "1000") int limite) {
        return db.sql("""
                SELECT * FROM movimientos_inventario
                WHERE (CAST(:producto AS BIGINT) IS NULL OR producto_id = CAST(:producto AS BIGINT))
                  AND (CAST(:tipo AS TEXT) IS NULL OR tipo_movimiento = CAST(:tipo AS TEXT))
                ORDER BY fecha_movimiento DESC, id DESC LIMIT :limite""")
                .param("producto", productoId).param("tipo", tipo).param("limite", Math.clamp(limite, 1, 5000))
                .query().listOfRows();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    @Operation(summary = "Registrar ajuste manual de inventario")
    public Map<String, Object> ajustar(@Valid @RequestBody Ajuste d, @AuthenticationPrincipal UsuarioActual yo) {
        long id = inventario.mover(d.productoId(), yo.id(), d.tipo(), d.cantidad(), d.motivo(), null, null);
        return tabla.obtener("movimientos_inventario", id);
    }
}
