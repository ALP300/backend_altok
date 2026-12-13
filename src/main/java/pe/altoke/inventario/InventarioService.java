package pe.altoke.inventario;

import java.time.OffsetDateTime;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.altoke.comun.ApiException;
import pe.altoke.comun.Tabla;
import pe.altoke.comun.Valores;

/** Único lugar donde cambia stock_actual: cada cambio deja su movimiento en el kardex. */
@Service
public class InventarioService {
    private static final Set<String> ENTRADAS = Set.of("ENTRADA_COMPRA", "AJUSTE_POSITIVO", "DEVOLUCION_CLIENTE");

    private final JdbcClient db;
    private final Tabla tabla;

    public InventarioService(JdbcClient db, Tabla tabla) {
        this.db = db;
        this.tabla = tabla;
    }

    /**
     * Bloquea el producto hasta el fin de la transacción, de modo que dos ventas simultáneas no puedan
     * vender la misma unidad. Con varios productos, llamar en orden de id para evitar interbloqueos.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long mover(long productoId, long usuarioId, String tipo, int cantidad, String motivo, Long compraId, Long ventaId) {
        var producto = tabla.bloquear("productos", productoId);
        int anterior = (Integer) producto.get("stock_actual");
        long nuevo = (long) anterior + (ENTRADAS.contains(tipo) ? cantidad : -cantidad);
        if (nuevo < 0) {
            throw ApiException.conflicto("Stock insuficiente para \"" + producto.get("nombre") + "\" (disponible " + anterior + ")");
        }
        if (nuevo > Integer.MAX_VALUE) {
            throw ApiException.invalido("La cantidad es demasiado grande");
        }
        // clock_timestamp() y no NOW(): NOW() es la hora en que empezó la transacción, y si esta esperó
        // a otra venta el kardex quedaría desordenado.
        OffsetDateTime fecha = db.sql("UPDATE productos SET stock_actual = :stock WHERE id = :id RETURNING clock_timestamp()")
                .param("stock", (int) nuevo).param("id", productoId).query(OffsetDateTime.class).single();
        return tabla.insertar("movimientos_inventario", new Valores()
                .con("producto_id", productoId)
                .con("usuario_id", usuarioId)
                .con("compra_id", compraId)
                .con("venta_id", ventaId)
                .con("tipo_movimiento", tipo)
                .con("cantidad", cantidad)
                .con("stock_anterior", anterior)
                .con("stock_nuevo", (int) nuevo)
                .con("motivo", motivo)
                .con("fecha_movimiento", fecha));
    }
}
