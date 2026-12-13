package pe.altoke.comun;

import java.util.Map;
import java.util.stream.Collectors;
import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Todas las respuestas de error tienen la forma {"status": 400, "message": "..."}. */
@RestControllerAdvice
public class ManejadorErrores {
    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    private static final Map<String, String> RESTRICCIONES = Map.ofEntries(
            Map.entry("uq_turnos_caja_abierto_por_caja", "Esa caja ya tiene un turno abierto"),
            Map.entry("uq_turnos_caja_abierto_por_usuario", "Ya tienes un turno abierto"),
            Map.entry("uq_compras_comprobante_proveedor", "Ese comprobante ya está registrado para el proveedor"),
            Map.entry("uq_clientes_documento", "Ya existe un cliente con ese documento"),
            Map.entry("usuarios_username_key", "Ese nombre de usuario ya existe"),
            Map.entry("usuarios_email_key", "Ese email ya está en uso"),
            Map.entry("usuarios_dni_key", "Ese DNI ya está en uso"),
            Map.entry("categorias_nombre_key", "Ya existe una categoría con ese nombre"),
            Map.entry("productos_codigo_barras_key", "Ya existe un producto con ese código de barras"),
            Map.entry("productos_sku_key", "Ya existe un producto con ese SKU"),
            Map.entry("proveedores_ruc_key", "Ya existe un proveedor con ese RUC"),
            Map.entry("cajas_codigo_key", "Ya existe una caja con ese código"),
            Map.entry("fk_productos_categoria", "La categoría no existe"),
            Map.entry("fk_usuarios_rol", "El rol no existe"),
            Map.entry("fk_compras_proveedor", "El proveedor no existe"),
            Map.entry("chk_usuarios_email_valido", "El email no es válido"),
            Map.entry("chk_clientes_email_valido", "El email no es válido"),
            Map.entry("chk_proveedores_email_valido", "El email no es válido"));

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> negocio(ApiException e) {
        return cuerpo(e.status(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validacion(MethodArgumentNotValidException e) {
        return cuerpo(HttpStatus.BAD_REQUEST, e.getBindingResult().getFieldErrors().stream()
                .map(f -> aSnake(f.getField()) + ": " + f.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; ")));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Map<String, Object>> formato(Exception e) {
        return cuerpo(HttpStatus.BAD_REQUEST, "Los datos enviados no tienen el formato correcto");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Map<String, Object>> permiso(AccessDeniedException e) {
        return cuerpo(HttpStatus.FORBIDDEN, "No tienes permiso para esta acción.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, Object>> integridad(DataIntegrityViolationException e) {
        String restriccion = null;
        String estado = "";
        if (e.getMostSpecificCause() instanceof PSQLException pg) {
            estado = pg.getSQLState();
            restriccion = pg.getServerErrorMessage() == null ? null : pg.getServerErrorMessage().getConstraint();
        }
        log.warn("Restricción de BD incumplida: {} ({})", restriccion, estado);
        boolean duplicado = "23505".equals(estado);
        String porDefecto = duplicado ? "Ya existe un registro con esos datos" : "Los datos no cumplen las reglas de la base de datos";
        String mensaje = restriccion == null ? porDefecto : RESTRICCIONES.getOrDefault(restriccion, porDefecto);
        return cuerpo(duplicado ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST, mensaje);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> otros(Exception e) {
        if (e instanceof ErrorResponse r) { // 404, 405, 415... de Spring
            HttpStatus s = HttpStatus.resolve(r.getStatusCode().value());
            return cuerpo(r.getStatusCode(), s == null ? "Solicitud no válida" : s.getReasonPhrase());
        }
        log.error("Error no controlado", e);
        return cuerpo(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error interno. Inténtalo de nuevo.");
    }

    private static ResponseEntity<Map<String, Object>> cuerpo(HttpStatusCode status, String mensaje) {
        return ResponseEntity.status(status).body(Map.of("status", status.value(), "message", mensaje));
    }

    private static String aSnake(String campo) {
        return campo.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase();
    }
}
