package pe.altoke.comun;

/** Expresiones de permisos, equivalentes a las pantallas que el frontend muestra a cada rol. */
public final class Roles {
    public static final String ADMIN = "hasRole('ADMIN')";
    public static final String JEFES = "hasAnyRole('ADMIN','SUPERVISOR')";
    public static final String CAJA = "hasAnyRole('ADMIN','SUPERVISOR','CAJERO')";
    public static final String ALMACEN = "hasAnyRole('ADMIN','SUPERVISOR','ALMACENERO')";

    private Roles() {
    }
}
