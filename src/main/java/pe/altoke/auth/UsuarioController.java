package pe.altoke.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import pe.altoke.comun.ApiException;
import pe.altoke.comun.Roles;
import pe.altoke.comun.Tabla;
import pe.altoke.comun.Valores;

@RestController
@RequestMapping("/api/usuarios")
@PreAuthorize(Roles.ADMIN)
@Tag(name = "Usuarios", description = "Gestión de usuarios (solo ADMIN)")
public class UsuarioController {

    public record UsuarioDatos(
            @NotNull Long rolId,
            @NotNull @Pattern(regexp = "\\S{3,50}", message = "debe tener de 3 a 50 caracteres sin espacios") String username,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 2, max = 120) String nombreCompleto,
            @Pattern(regexp = "|\\d{8,15}", message = "debe tener de 8 a 15 dígitos") String dni,
            @Size(max = 20) String telefono,
            Boolean activo,
            @Size(min = 8, max = 72) String password) {
    }

    private final UsuarioRepositorio usuarios;
    private final Tabla tabla;
    private final PasswordEncoder encoder;

    public UsuarioController(UsuarioRepositorio usuarios, Tabla tabla, PasswordEncoder encoder) {
        this.usuarios = usuarios;
        this.tabla = tabla;
        this.encoder = encoder;
    }

    @GetMapping
    @Operation(summary = "Listar usuarios")
    public List<Map<String, Object>> listar() {
        return usuarios.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener usuario por ID")
    public Map<String, Object> obtener(@PathVariable long id) {
        return usuarios.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear usuario")
    public Map<String, Object> crear(@Valid @RequestBody UsuarioDatos d) {
        if (d.password() == null) {
            throw ApiException.invalido("password: es obligatoria para crear un usuario (mínimo 8 caracteres)");
        }
        return usuarios.obtener(tabla.insertar("usuarios", valores(d)));
    }

    /** Si se envía password, también la restablece. */
    @PutMapping("/{id}")
    @Operation(summary = "Actualizar usuario", description = "Si se envía password, también la restablece.")
    public Map<String, Object> editar(@PathVariable long id, @Valid @RequestBody UsuarioDatos d,
                                      @AuthenticationPrincipal UsuarioActual yo) {
        if (id == yo.id()) {
            boolean cambiaRol = !d.rolId().equals(usuarios.obtener(id).get("rol_id"));
            if (cambiaRol || Boolean.FALSE.equals(d.activo())) {
                throw ApiException.invalido("No puedes desactivarte ni cambiar tu propio rol");
            }
        }
        tabla.actualizar("usuarios", id, valores(d));
        return usuarios.obtener(id);
    }

    @PatchMapping("/{id}/activo")
    @Operation(summary = "Activar o desactivar usuario")
    public Map<String, Object> alternar(@PathVariable long id, @AuthenticationPrincipal UsuarioActual yo) {
        if (id == yo.id()) {
            throw ApiException.invalido("No puedes desactivar tu propio usuario");
        }
        tabla.alternarActivo("usuarios", id);
        return usuarios.obtener(id);
    }

    private Valores valores(UsuarioDatos d) {
        return new Valores()
                .con("rol_id", d.rolId())
                .con("username", d.username())
                .con("email", d.email())
                .con("nombre_completo", d.nombreCompleto())
                .con("dni", d.dni())
                .con("telefono", d.telefono())
                .siHay("activo", d.activo())
                .siHay("password_hash", d.password() == null ? null : encoder.encode(d.password()));
    }
}
