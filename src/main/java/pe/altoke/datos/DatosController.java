package pe.altoke.datos;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.auth.UsuarioRepositorio;
import pe.altoke.compras.CompraService;
import pe.altoke.comun.Tabla;
import pe.altoke.ventas.VentaService;

@RestController
@RequestMapping("/api")
@Tag(name = "Sistema y Dashboard", description = "Estado del servicio, carga inicial e indicadores")
public class DatosController {
    private static final int LIMITE = 1000;

    private final JdbcClient db;
    private final Tabla tabla;
    private final UsuarioRepositorio usuarios;
    private final VentaService ventas;
    private final CompraService compras;

    public DatosController(JdbcClient db, Tabla tabla, UsuarioRepositorio usuarios, VentaService ventas, CompraService compras) {
        this.db = db;
        this.tabla = tabla;
        this.usuarios = usuarios;
        this.ventas = ventas;
        this.compras = compras;
    }

    @GetMapping("/salud")
    @Operation(summary = "Verificar estado del servicio y conexión a BD")
    @SecurityRequirements
    public Map<String, String> salud() {
        db.sql("SELECT 1").query(Integer.class).single();
        return Map.of("estado", "ok");
    }

    /**
     * Todas las colecciones en un solo objeto, con la misma forma que el "altoke_db" que el frontend guarda
     * en localStorage. Lo que el rol no puede consultar llega vacío o reducido.
     * Ventas, compras y movimientos: los 1000 más recientes, en orden ascendente como en el frontend.
     */
    @GetMapping("/datos")
    @Transactional(readOnly = true)
    @Operation(summary = "Carga consolidada de catálogos y movimientos recientes según rol")
    public Map<String, Object> datos(@AuthenticationPrincipal UsuarioActual yo) {
        boolean cajero = yo.rol().equals("CAJERO");
        boolean almacenero = yo.rol().equals("ALMACENERO");
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("roles", tabla.listar("roles"));
        d.put("usuarios", yo.rol().equals("ADMIN") ? usuarios.listar() : usuarios.listarNombres());
        d.put("categorias", tabla.listar("categorias"));
        d.put("productos", tabla.listar("productos"));
        d.put("proveedores", cajero ? List.of() : tabla.listar("proveedores"));
        d.put("clientes", almacenero
                ? db.sql("SELECT id, nombre_completo, activo FROM clientes ORDER BY id").query().listOfRows()
                : tabla.listar("clientes"));
        d.put("cajas", tabla.listar("cajas"));
        d.put("turnos_caja", tabla.listar("turnos_caja"));
        d.put("ventas", ventas.listar(null, null, null, LIMITE).reversed());
        // Al cajero el dashboard solo le muestra cuántas compras hay pendientes
        d.put("compras", cajero
                ? db.sql("SELECT id, estado FROM compras WHERE estado = 'PENDIENTE' ORDER BY id").query().listOfRows()
                : compras.listar(LIMITE).reversed());
        d.put("movimientos_inventario", cajero ? List.of() : db.sql("""
                SELECT * FROM (SELECT * FROM movimientos_inventario ORDER BY fecha_movimiento DESC, id DESC LIMIT :n) m
                ORDER BY fecha_movimiento, id""").param("n", LIMITE).query().listOfRows());
        return d;
    }

    /** Indicadores calculados sobre todo el historial. "Hoy" es el día en Lima. */
    @GetMapping("/dashboard")
    @Transactional(readOnly = true)
    @Operation(summary = "Indicadores generales del negocio")
    public Map<String, Object> dashboard() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("ventas_hoy", db.sql("""
                SELECT COUNT(*) AS comprobantes, COALESCE(SUM(total), 0) AS total FROM ventas
                WHERE estado = 'COMPLETADA'
                  AND fecha_venta >= date_trunc('day', NOW() AT TIME ZONE 'America/Lima') AT TIME ZONE 'America/Lima'""")
                .query().singleRow());
        d.put("recaudado", db.sql("""
                SELECT COALESCE(SUM(total), 0) AS total, COALESCE(SUM(igv), 0) AS igv FROM ventas
                WHERE estado = 'COMPLETADA'""").query().singleRow());
        d.put("por_metodo_pago", db.sql("""
                SELECT metodo_pago, COUNT(*) AS cantidad, SUM(total) AS total FROM ventas
                WHERE estado = 'COMPLETADA' GROUP BY metodo_pago ORDER BY SUM(total) DESC""").query().listOfRows());
        d.put("stock_bajo", db.sql("""
                SELECT id, nombre, codigo_barras, stock_actual, stock_minimo, stock_minimo - stock_actual AS faltan
                FROM productos WHERE activo AND stock_actual <= stock_minimo ORDER BY faltan DESC, nombre""")
                .query().listOfRows());
        d.put("turnos_abiertos", db.sql("""
                SELECT t.id, t.codigo_turno, c.codigo AS caja, u.username AS cajero, t.fecha_apertura
                FROM turnos_caja t JOIN cajas c ON c.id = t.caja_id JOIN usuarios u ON u.id = t.usuario_id
                WHERE t.estado = 'ABIERTO' ORDER BY t.fecha_apertura""").query().listOfRows());
        d.put("compras_pendientes", db.sql("SELECT COUNT(*) FROM compras WHERE estado = 'PENDIENTE'")
                .query(Long.class).single());
        return d;
    }
}
