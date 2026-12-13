package pe.altoke.ventas;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
public class VentaService {

    /** El precio no se toma de la petición: siempre se cobra el de la base de datos. */
    public record Item(@NotNull Long productoId, @NotNull @Positive @Max(1_000_000) Integer cantidad) {
    }

    public record NuevaVenta(
            Long clienteId,
            @NotNull @Pattern(regexp = "TICKET|BOLETA|FACTURA", message = "debe ser TICKET, BOLETA o FACTURA") String tipoComprobante,
            @NotNull @Pattern(regexp = "EFECTIVO|TARJETA|YAPE|PLIN|TRANSFERENCIA", message = "no es un método de pago admitido") String metodoPago,
            @Size(max = 80) String referenciaPago,
            @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal montoRecibido,
            String observaciones,
            @NotEmpty @Size(max = 500) List<@Valid @NotNull Item> items) {
    }

    private record Linea(long productoId, int cantidad, BigDecimal precio, Igv importe) {
    }

    private static final Map<String, String> SERIES = Map.of("TICKET", "T001", "BOLETA", "B001", "FACTURA", "F001");

    private final JdbcClient db;
    private final Tabla tabla;
    private final InventarioService inventario;

    public VentaService(JdbcClient db, Tabla tabla, InventarioService inventario) {
        this.db = db;
        this.tabla = tabla;
        this.inventario = inventario;
    }

    /** Las fechas se interpretan como días completos en Lima. */
    public List<Map<String, Object>> listar(String estado, LocalDate desde, LocalDate hasta, int limite) {
        return conDetalle(db.sql("""
                SELECT * FROM ventas
                WHERE (CAST(:estado AS TEXT) IS NULL OR estado = CAST(:estado AS TEXT))
                  AND (CAST(:desde AS DATE) IS NULL OR fecha_venta >= CAST(CAST(:desde AS DATE) AS TIMESTAMP) AT TIME ZONE 'America/Lima')
                  AND (CAST(:hasta AS DATE) IS NULL OR fecha_venta < CAST(CAST(:hasta AS DATE) + 1 AS TIMESTAMP) AT TIME ZONE 'America/Lima')
                ORDER BY fecha_venta DESC, id DESC LIMIT :limite""")
                .param("estado", estado).param("desde", desde).param("hasta", hasta)
                .param("limite", Math.clamp(limite, 1, 5000))
                .query().listOfRows());
    }

    public Map<String, Object> obtener(long id) {
        return conDetalle(List.of(tabla.obtener("ventas", id))).getFirst();
    }

    @Transactional
    public Map<String, Object> crear(NuevaVenta d, UsuarioActual yo) {
        // Bloquea el turno: no puede cerrarse mientras se registra la venta
        long turnoId = db.sql("SELECT id FROM turnos_caja WHERE usuario_id = :yo AND estado = 'ABIERTO' FOR NO KEY UPDATE")
                .param("yo", yo.id()).query(Long.class).optional()
                .orElseThrow(() -> ApiException.conflicto("Debes abrir un turno de caja"));
        validarCliente(d);

        // Agrupa repetidos (la BD admite una línea por producto) y ordena por id: orden fijo de bloqueo
        TreeMap<Long, Integer> cantidades = new TreeMap<>();
        d.items().forEach(i -> cantidades.merge(i.productoId(), i.cantidad(), Integer::sum));
        List<Linea> lineas = cantidades.entrySet().stream().map(e -> linea(e.getKey(), e.getValue())).toList();
        Igv total = lineas.stream().map(Linea::importe).reduce(Igv.CERO, Igv::mas);

        boolean efectivo = d.metodoPago().equals("EFECTIVO");
        BigDecimal recibido = efectivo ? d.montoRecibido() : total.total();
        if (recibido == null || recibido.compareTo(total.total()) < 0) {
            throw ApiException.invalido("El monto recibido es menor al total");
        }

        String serie = SERIES.get(d.tipoComprobante());
        String numero = siguienteCorrelativo(d.tipoComprobante(), serie);
        long id = tabla.insertar("ventas", new Valores()
                .con("turno_caja_id", turnoId)
                .con("usuario_id", yo.id())
                .con("cliente_id", d.clienteId())
                .con("tipo_comprobante", d.tipoComprobante())
                .con("serie", serie)
                .con("numero_correlativo", numero)
                .con("metodo_pago", d.metodoPago())
                .con("referencia_pago", d.referenciaPago())
                .con("tasa_igv", Igv.TASA)
                .con("subtotal", total.subtotal())
                .con("igv", total.igv())
                .con("total", total.total())
                .con("monto_recibido", recibido)
                .con("vuelto", recibido.subtract(total.total()))
                .con("observaciones", d.observaciones()));

        for (Linea l : lineas) {
            tabla.insertar("detalle_ventas", new Valores()
                    .con("venta_id", id)
                    .con("producto_id", l.productoId())
                    .con("cantidad", l.cantidad())
                    .con("precio_unitario", l.precio())
                    .con("subtotal_linea", l.importe().subtotal())
                    .con("igv_linea", l.importe().igv())
                    .con("total_linea", l.importe().total()));
            inventario.mover(l.productoId(), yo.id(), "SALIDA_VENTA", l.cantidad(),
                    "Salida por venta " + serie + "-" + numero, null, id);
        }
        sumarAlTurno(turnoId, efectivo, total.total());
        return obtener(id);
    }

    /** Devuelve el stock y descuenta el importe del turno si sigue abierto; un arqueo cerrado no se modifica. */
    @Transactional
    public Map<String, Object> anular(long id, String motivo, UsuarioActual yo) {
        Map<String, Object> venta = tabla.bloquear("ventas", id);
        if ("ANULADA".equals(venta.get("estado"))) {
            throw ApiException.conflicto("La venta ya está anulada");
        }
        Map<String, Object> turno = tabla.bloquear("turnos_caja", (Long) venta.get("turno_caja_id"));
        if ("ABIERTO".equals(turno.get("estado"))) {
            sumarAlTurno((Long) turno.get("id"), "EFECTIVO".equals(venta.get("metodo_pago")),
                    ((BigDecimal) venta.get("total")).negate());
        }
        String comprobante = venta.get("serie") + "-" + venta.get("numero_correlativo");
        db.sql("SELECT * FROM detalle_ventas WHERE venta_id = :id ORDER BY producto_id").param("id", id).query().listOfRows()
                .forEach(l -> inventario.mover((Long) l.get("producto_id"), yo.id(), "DEVOLUCION_CLIENTE",
                        (Integer) l.get("cantidad"), "Anulación de venta " + comprobante, null, id));
        tabla.actualizar("ventas", id, new Valores()
                .con("estado", "ANULADA").con("vuelto", BigDecimal.ZERO).siHay("observaciones", motivo));
        return obtener(id);
    }

    private List<Map<String, Object>> conDetalle(List<Map<String, Object>> ventas) {
        return tabla.conDetalle(ventas, "detalle_ventas", "venta_id");
    }

    private void validarCliente(NuevaVenta d) {
        boolean factura = d.tipoComprobante().equals("FACTURA");
        if (d.clienteId() == null) {
            if (factura) {
                throw ApiException.invalido("La factura requiere un cliente con RUC");
            }
            return;
        }
        Map<String, Object> cliente = tabla.obtener("clientes", d.clienteId());
        if (!Boolean.TRUE.equals(cliente.get("activo"))) {
            throw ApiException.invalido("El cliente está desactivado");
        }
        if (factura && !"RUC".equals(cliente.get("tipo_documento"))) {
            throw ApiException.invalido("La factura requiere un cliente con RUC");
        }
    }

    private Linea linea(long productoId, int cantidad) {
        Map<String, Object> p = tabla.bloquear("productos", productoId);
        if (!Boolean.TRUE.equals(p.get("activo"))) {
            throw ApiException.conflicto("\"" + p.get("nombre") + "\" está desactivado");
        }
        BigDecimal precio = (BigDecimal) p.get("precio_venta");
        return new Linea(productoId, cantidad, precio, Igv.incluido(precio, cantidad, (Boolean) p.get("afecto_igv")));
    }

    /** El candado por serie (se libera al terminar la transacción) evita correlativos repetidos o con saltos. */
    private String siguienteCorrelativo(String tipo, String serie) {
        db.sql("SELECT pg_advisory_xact_lock(hashtext(:clave))").param("clave", "correlativo:" + tipo + serie)
                .query((rs, n) -> n).list();
        return db.sql("""
                SELECT LPAD(CAST(COALESCE(MAX(CAST(numero_correlativo AS BIGINT)), 0) + 1 AS TEXT), 8, '0') FROM ventas
                WHERE tipo_comprobante = :tipo AND serie = :serie""")
                .param("tipo", tipo).param("serie", serie).query(String.class).single();
    }

    private void sumarAlTurno(long turnoId, boolean efectivo, BigDecimal monto) {
        String columna = efectivo ? "total_ventas_efectivo" : "total_ventas_digital";
        db.sql("UPDATE turnos_caja SET " + columna + " = " + columna + " + :monto WHERE id = :id")
                .param("monto", monto).param("id", turnoId).update();
    }
}
