package pe.altoke.compras;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.comun.ApiException;
import pe.altoke.comun.Igv;
import pe.altoke.comun.Tabla;
import pe.altoke.comun.Valores;
import pe.altoke.inventario.InventarioService;

@Service
public class CompraService {

    /** costo_unitario va sin IGV. */
    public record Item(
            @NotNull Long productoId,
            @NotNull @Positive @Max(1_000_000) Integer cantidad,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal costoUnitario,
            LocalDate fechaVencimiento) {
    }

    public record NuevaCompra(
            @NotNull Long proveedorId,
            @NotNull @Pattern(regexp = "FACTURA|BOLETA|GUIA_REMISION|NOTA_CREDITO|OTRO", message = "no es un comprobante admitido") String tipoComprobante,
            @NotBlank @Size(max = 10) String serie,
            @NotBlank @Size(max = 20) String numeroComprobante,
            String observaciones,
            @NotEmpty @Size(max = 500) List<@Valid @NotNull Item> items,
            Boolean recibida) {
    }

    private final JdbcClient db;
    private final Tabla tabla;
    private final InventarioService inventario;

    public CompraService(JdbcClient db, Tabla tabla, InventarioService inventario) {
        this.db = db;
        this.tabla = tabla;
        this.inventario = inventario;
    }

    public List<Map<String, Object>> listar(int limite) {
        return conDetalle(db.sql("SELECT * FROM compras ORDER BY fecha_compra DESC, id DESC LIMIT :limite")
                .param("limite", Math.clamp(limite, 1, 5000)).query().listOfRows());
    }

    public Map<String, Object> obtener(long id) {
        return conDetalle(List.of(tabla.obtener("compras", id))).getFirst();
    }

    @Transactional
    public Map<String, Object> crear(NuevaCompra d, UsuarioActual yo) {
        TreeMap<Long, Item> items = new TreeMap<>();
        d.items().forEach(i -> items.merge(i.productoId(), i, CompraService::unir));

        Igv total = Igv.CERO;
        TreeMap<Long, Igv> importes = new TreeMap<>();
        for (Item i : items.values()) {
            boolean afecto = (Boolean) tabla.obtener("productos", i.productoId()).get("afecto_igv");
            Igv importe = Igv.adicional(i.costoUnitario(), i.cantidad(), afecto);
            importes.put(i.productoId(), importe);
            total = total.mas(importe);
        }
        long id = tabla.insertar("compras", new Valores()
                .con("proveedor_id", d.proveedorId())
                .con("usuario_id", yo.id())
                .con("tipo_comprobante", d.tipoComprobante())
                .con("serie", d.serie())
                .con("numero_comprobante", d.numeroComprobante())
                .con("subtotal", total.subtotal())
                .con("igv", total.igv())
                .con("total", total.total())
                .con("estado", "PENDIENTE")
                .con("observaciones", d.observaciones()));
        for (Item i : items.values()) {
            Igv importe = importes.get(i.productoId());
            tabla.insertar("detalle_compras", new Valores()
                    .con("compra_id", id)
                    .con("producto_id", i.productoId())
                    .con("cantidad", i.cantidad())
                    .con("costo_unitario", i.costoUnitario())
                    .con("subtotal_linea", importe.subtotal())
                    .con("igv_linea", importe.igv())
                    .con("total_linea", importe.total())
                    .con("fecha_vencimiento", i.fechaVencimiento()));
        }
        return Boolean.TRUE.equals(d.recibida()) ? recibir(id, yo) : obtener(id);
    }

    /** Ingresa la mercadería al stock y actualiza el último costo de cada producto. */
    @Transactional
    public Map<String, Object> recibir(long id, UsuarioActual yo) {
        Map<String, Object> compra = pendiente(id);
        String motivo = "Ingreso por compra " + compra.get("serie") + "-" + compra.get("numero_comprobante");
        db.sql("SELECT * FROM detalle_compras WHERE compra_id = :id ORDER BY producto_id").param("id", id).query().listOfRows()
                .forEach(l -> {
                    long productoId = (Long) l.get("producto_id");
                    inventario.mover(productoId, yo.id(), "ENTRADA_COMPRA", (Integer) l.get("cantidad"), motivo, id, null);
                    tabla.actualizar("productos", productoId, Map.of("precio_compra", l.get("costo_unitario")));
                });
        tabla.actualizar("compras", id, Map.of("estado", "RECIBIDA"));
        return obtener(id);
    }

    @Transactional
    public Map<String, Object> anular(long id) {
        pendiente(id);
        tabla.actualizar("compras", id, Map.of("estado", "ANULADA"));
        return obtener(id);
    }

    private List<Map<String, Object>> conDetalle(List<Map<String, Object>> compras) {
        return tabla.conDetalle(compras, "detalle_compras", "compra_id");
    }

    private Map<String, Object> pendiente(long id) {
        Map<String, Object> compra = tabla.bloquear("compras", id);
        if (!"PENDIENTE".equals(compra.get("estado"))) {
            throw ApiException.conflicto("La compra ya está " + compra.get("estado").toString().toLowerCase());
        }
        return compra;
    }

    /** La BD admite una sola línea por producto en cada compra. */
    private static Item unir(Item a, Item b) {
        if (a.costoUnitario().compareTo(b.costoUnitario()) != 0 || !Objects.equals(a.fechaVencimiento(), b.fechaVencimiento())) {
            throw ApiException.invalido("Hay un producto repetido con distinto costo o vencimiento; regístralo en otra compra");
        }
        return new Item(a.productoId(), a.cantidad() + b.cantidad(), a.costoUnitario(), a.fechaVencimiento());
    }
}
