package pe.altoke.comun;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Operaciones comunes sobre las tablas. Las filas se devuelven como mapas columna-valor, que en JSON
 * quedan con los mismos nombres snake_case que usa el frontend. Los nombres de tabla y columna vienen
 * siempre del código, nunca de la petición.
 */
@Component
public class Tabla {
    private final JdbcClient db;

    public Tabla(JdbcClient db) {
        this.db = db;
    }

    public List<Map<String, Object>> listar(String tabla) {
        return db.sql("SELECT * FROM " + tabla + " ORDER BY id").query().listOfRows();
    }

    public Map<String, Object> obtener(String tabla, long id) {
        return primera(db.sql("SELECT * FROM " + tabla + " WHERE id = :id").param("id", id).query().listOfRows(), id);
    }

    /** Lee la fila y la bloquea hasta el fin de la transacción. */
    public Map<String, Object> bloquear(String tabla, long id) {
        return primera(db.sql("SELECT * FROM " + tabla + " WHERE id = :id FOR NO KEY UPDATE")
                .param("id", id).query().listOfRows(), id);
    }

    public long insertar(String tabla, Map<String, Object> valores) {
        String columnas = String.join(", ", valores.keySet());
        String parametros = valores.keySet().stream().map(c -> ":" + c).collect(Collectors.joining(", "));
        return db.sql("INSERT INTO " + tabla + " (" + columnas + ") VALUES (" + parametros + ") RETURNING id")
                .params(valores).query(Long.class).single();
    }

    public void actualizar(String tabla, long id, Map<String, Object> valores) {
        String cambios = valores.keySet().stream().map(c -> c + " = :" + c).collect(Collectors.joining(", "));
        int filas = db.sql("UPDATE " + tabla + " SET " + cambios + " WHERE id = :id")
                .params(valores).param("id", id).update();
        if (filas == 0) {
            throw ApiException.noEncontrado("El registro " + id);
        }
    }

    public Map<String, Object> guardar(String tabla, Long id, Map<String, Object> valores) {
        if (id == null) {
            return obtener(tabla, insertar(tabla, valores));
        }
        actualizar(tabla, id, valores);
        return obtener(tabla, id);
    }

    public Map<String, Object> alternarActivo(String tabla, long id) {
        return primera(db.sql("UPDATE " + tabla + " SET activo = NOT activo WHERE id = :id RETURNING *")
                .param("id", id).query().listOfRows(), id);
    }

    /** Agrega a cada cabecera (venta o compra) su lista "detalle" con una sola consulta adicional. */
    public List<Map<String, Object>> conDetalle(List<Map<String, Object>> cabeceras, String tablaDetalle, String columnaPadre) {
        if (cabeceras.isEmpty()) {
            return cabeceras;
        }
        Map<Object, List<Map<String, Object>>> porPadre = new HashMap<>();
        cabeceras.forEach(c -> porPadre.put(c.get("id"), new ArrayList<>()));
        db.sql("SELECT * FROM " + tablaDetalle + " WHERE " + columnaPadre + " IN (:ids) ORDER BY id")
                .param("ids", porPadre.keySet()).query().listOfRows()
                .forEach(d -> porPadre.get(d.get(columnaPadre)).add(d));
        cabeceras.forEach(c -> c.put("detalle", porPadre.get(c.get("id"))));
        return cabeceras;
    }

    private static Map<String, Object> primera(List<Map<String, Object>> filas, long id) {
        if (filas.isEmpty()) {
            throw ApiException.noEncontrado("El registro " + id);
        }
        return filas.getFirst();
    }
}
