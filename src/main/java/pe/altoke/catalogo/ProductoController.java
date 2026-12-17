package pe.altoke.catalogo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.comun.ApiException;
import pe.altoke.comun.Roles;
import pe.altoke.comun.Tabla;
import pe.altoke.comun.Valores;
import pe.altoke.inventario.InventarioService;

@RestController
@RequestMapping("/api/productos")
@Tag(name = "Productos", description = "Catálogo de productos y lectura por código de barras")
public class ProductoController {

    public record ProductoDatos(
            @NotNull Long categoriaId,
            @NotBlank @Size(min = 4, max = 50) String codigoBarras,
            @Size(max = 30) String sku,
            @NotBlank @Size(min = 2, max = 150) String nombre,
            String descripcion,
            @Size(max = 80) String marca,
            @Pattern(regexp = "UNIDAD|BOTELLA|LATA|PAQUETE|CAJA|BOLSA|KG|LITRO") String unidadMedida,
            @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal precioCompra,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal precioVenta,
            @PositiveOrZero Integer stockActual,
            @PositiveOrZero Integer stockMinimo,
            Boolean afectoIgv,
            Boolean activo) {

        /** stock_actual no va aquí: solo cambia a través del kardex. */
        Valores valores() {
            return new Valores()
                    .con("categoria_id", categoriaId)
                    .con("codigo_barras", codigoBarras)
                    .con("sku", sku)
                    .con("nombre", nombre)
                    .con("descripcion", descripcion)
                    .con("marca", marca)
                    .siHay("unidad_medida", unidadMedida)
                    .siHay("precio_compra", precioCompra)
                    .con("precio_venta", precioVenta)
                    .siHay("stock_minimo", stockMinimo)
                    .siHay("afecto_igv", afectoIgv)
                    .siHay("activo", activo);
        }
    }

    private final Tabla tabla;
    private final JdbcClient db;
    private final InventarioService inventario;

    public ProductoController(Tabla tabla, JdbcClient db, InventarioService inventario) {
        this.tabla = tabla;
        this.db = db;
        this.inventario = inventario;
    }

    @GetMapping
    @Operation(summary = "Listar productos")
    public List<Map<String, Object>> listar() {
        return tabla.listar("productos");
    }

    /** Para el lector de códigos de barras. */
    @GetMapping("/codigo/{codigo}")
    @Operation(summary = "Buscar producto activo por código de barras")
    public Map<String, Object> porCodigo(@PathVariable String codigo) {
        return db.sql("SELECT * FROM productos WHERE codigo_barras = :c AND activo").param("c", codigo.trim())
                .query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.noEncontrado("El producto"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.ALMACEN)
    @Transactional
    @Operation(summary = "Crear producto")
    public Map<String, Object> crear(@Valid @RequestBody ProductoDatos d, @AuthenticationPrincipal UsuarioActual yo) {
        long id = tabla.insertar("productos", d.valores());
        if (d.stockActual() != null && d.stockActual() > 0) {
            inventario.mover(id, yo.id(), "AJUSTE_POSITIVO", d.stockActual(), "Inventario inicial del producto", null, null);
        }
        return tabla.obtener("productos", id);
    }

    /** Si stock_actual llega distinto al registrado, la diferencia se anota como ajuste en el kardex. */
    @PutMapping("/{id}")
    @PreAuthorize(Roles.ALMACEN)
    @Transactional
    @Operation(summary = "Actualizar producto", description = "Si stock_actual difiere del actual, registra el ajuste en el kardex.")
    public Map<String, Object> editar(@PathVariable long id, @Valid @RequestBody ProductoDatos d,
                                      @AuthenticationPrincipal UsuarioActual yo) {
        tabla.actualizar("productos", id, d.valores()); // deja la fila bloqueada hasta el commit
        Map<String, Object> producto = tabla.obtener("productos", id);
        int diferencia = d.stockActual() == null ? 0 : d.stockActual() - (Integer) producto.get("stock_actual");
        if (diferencia == 0) {
            return producto;
        }
        inventario.mover(id, yo.id(), diferencia > 0 ? "AJUSTE_POSITIVO" : "AJUSTE_NEGATIVO", Math.abs(diferencia),
                "Corrección de stock desde la ficha del producto", null, null);
        return tabla.obtener("productos", id);
    }

    @PatchMapping("/{id}/activo")
    @PreAuthorize(Roles.ALMACEN)
    @Operation(summary = "Activar o desactivar producto")
    public Map<String, Object> alternar(@PathVariable long id) {
        return tabla.alternarActivo("productos", id);
    }
}
