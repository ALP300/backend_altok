package pe.altoke.caja;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.altoke.auth.UsuarioActual;
import pe.altoke.comun.ApiException;
import pe.altoke.comun.Roles;
import pe.altoke.comun.Tabla;

@RestController
@RequestMapping("/api/turnos-caja")
@PreAuthorize(Roles.CAJA)
@Tag(name = "Turnos de caja", description = "Apertura, consulta y cierre de turnos de caja")
public class TurnoController {

    public record Apertura(@NotNull Long cajaId, @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal montoInicial) {
    }

    public record Cierre(@NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal montoRealCierre, String observaciones) {
    }

    private final JdbcClient db;
    private final Tabla tabla;

    public TurnoController(JdbcClient db, Tabla tabla) {
        this.db = db;
        this.tabla = tabla;
    }

    /** Administración y supervisión ven todos los turnos; el cajero, solo los suyos. */
    @GetMapping
    @Operation(summary = "Listar turnos de caja")
    public List<Map<String, Object>> listar(@AuthenticationPrincipal UsuarioActual yo) {
        return db.sql("SELECT * FROM turnos_caja WHERE :todos OR usuario_id = :yo ORDER BY fecha_apertura DESC")
                .param("todos", yo.esJefe()).param("yo", yo.id()).query().listOfRows();
    }

    /** Turno abierto del usuario, o 204 si no tiene. */
    @GetMapping("/abierto")
    @Operation(summary = "Obtener turno abierto del usuario actual")
    public ResponseEntity<Map<String, Object>> abierto(@AuthenticationPrincipal UsuarioActual yo) {
        return db.sql("SELECT * FROM turnos_caja WHERE usuario_id = :yo AND estado = 'ABIERTO'")
                .param("yo", yo.id()).query().listOfRows().stream().findFirst()
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Que haya un solo turno abierto por caja y por cajero lo garantizan los índices únicos de la BD. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    @Operation(summary = "Abrir un turno de caja")
    public Map<String, Object> abrir(@Valid @RequestBody Apertura d, @AuthenticationPrincipal UsuarioActual yo) {
        if (!Boolean.TRUE.equals(tabla.obtener("cajas", d.cajaId()).get("activo"))) {
            throw ApiException.conflicto("Esa caja está desactivada");
        }
        long id = db.sql("SELECT nextval(pg_get_serial_sequence('turnos_caja', 'id'))").query(Long.class).single();
        db.sql("INSERT INTO turnos_caja (id, codigo_turno, caja_id, usuario_id, monto_inicial) VALUES (:id, :codigo, :caja, :yo, :monto)")
                .param("id", id).param("codigo", "TURNO-%04d".formatted(id)).param("caja", d.cajaId())
                .param("yo", yo.id()).param("monto", d.montoInicial()).update();
        return tabla.obtener("turnos_caja", id);
    }

    @PostMapping("/{id}/cerrar")
    @Transactional
    @Operation(summary = "Cerrar un turno de caja")
    public Map<String, Object> cerrar(@PathVariable long id, @Valid @RequestBody Cierre d, @AuthenticationPrincipal UsuarioActual yo) {
        Map<String, Object> turno = tabla.bloquear("turnos_caja", id);
        if (!yo.esJefe() && !turno.get("usuario_id").equals(yo.id())) {
            throw ApiException.prohibido("Solo puedes cerrar tu propio turno");
        }
        if (!"ABIERTO".equals(turno.get("estado"))) {
            throw ApiException.conflicto("El turno ya está cerrado");
        }
        db.sql("""
                UPDATE turnos_caja SET estado = 'CERRADO', fecha_cierre = NOW(),
                    monto_esperado_cierre = monto_inicial + total_ventas_efectivo,
                    monto_real_cierre = :real,
                    diferencia = :real - (monto_inicial + total_ventas_efectivo),
                    observaciones = COALESCE(:obs, observaciones)
                WHERE id = :id""")
                .param("real", d.montoRealCierre())
                .param("obs", d.observaciones() == null || d.observaciones().isBlank() ? null : d.observaciones().trim())
                .param("id", id).update();
        return tabla.obtener("turnos_caja", id);
    }
}
