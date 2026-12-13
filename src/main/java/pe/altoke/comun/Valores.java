package pe.altoke.comun;

import java.util.LinkedHashMap;

/** Columnas a guardar. Los textos vacíos de los formularios se guardan como NULL. */
public class Valores extends LinkedHashMap<String, Object> {

    public Valores con(String columna, Object valor) {
        put(columna, limpiar(valor));
        return this;
    }

    /** Si no llega valor, omite la columna: aplica el DEFAULT al crear y conserva lo que había al editar. */
    public Valores siHay(String columna, Object valor) {
        Object limpio = limpiar(valor);
        if (limpio != null) {
            put(columna, limpio);
        }
        return this;
    }

    private static Object limpiar(Object valor) {
        return valor instanceof String s ? (s.isBlank() ? null : s.trim()) : valor;
    }
}
