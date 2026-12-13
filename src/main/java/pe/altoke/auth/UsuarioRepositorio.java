package pe.altoke.auth;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pe.altoke.comun.ApiException;

/** Único punto de lectura de usuarios: nunca devuelve password_hash hacia la API. */
@Repository
public class UsuarioRepositorio {
    private static final String PUBLICO = """
            SELECT u.id, u.rol_id, r.codigo AS rol, u.username, u.email, u.nombre_completo, u.dni, u.telefono,
                   u.activo, u.ultimo_acceso_at, u.created_at, u.updated_at
            FROM usuarios u JOIN roles r ON r.id = u.rol_id
            """;

    public record Credencial(long id, String passwordHash) {
    }

    private final JdbcClient db;

    public UsuarioRepositorio(JdbcClient db) {
        this.db = db;
    }

    public Optional<UsuarioActual> buscarActivo(long id) {
        return db.sql("""
                SELECT u.id, u.username, r.codigo AS rol FROM usuarios u JOIN roles r ON r.id = u.rol_id
                WHERE u.id = :id AND u.activo AND r.activo""")
                .param("id", id).query(UsuarioActual.class).optional();
    }

    public Optional<Credencial> credencial(String username) {
        return db.sql("""
                SELECT u.id, u.password_hash FROM usuarios u JOIN roles r ON r.id = u.rol_id
                WHERE u.username = :username AND u.activo AND r.activo""")
                .param("username", username).query(Credencial.class).optional();
    }

    public void registrarAcceso(long id) {
        db.sql("UPDATE usuarios SET ultimo_acceso_at = NOW() WHERE id = :id").param("id", id).update();
    }

    public void cambiarPassword(long id, String hash) {
        db.sql("UPDATE usuarios SET password_hash = :h WHERE id = :id").param("h", hash).param("id", id).update();
    }

    public List<Map<String, Object>> listar() {
        return db.sql(PUBLICO + " ORDER BY u.id").query().listOfRows();
    }

    /** Lo mínimo para mostrar el nombre del cajero o responsable en ventas, turnos y kardex. */
    public List<Map<String, Object>> listarNombres() {
        return db.sql("SELECT id, rol_id, username, nombre_completo, activo FROM usuarios ORDER BY id").query().listOfRows();
    }

    public Map<String, Object> obtener(long id) {
        return db.sql(PUBLICO + " WHERE u.id = :id").param("id", id).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.noEncontrado("El usuario"));
    }
}
