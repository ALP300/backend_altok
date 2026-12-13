package pe.altoke.catalogo;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.altoke.comun.Roles;
import pe.altoke.comun.Tabla;

/** Mantenimiento de categorías, proveedores, clientes y cajas. */
@RestController
@RequestMapping("/api")
public class CatalogoController {
    private final Tabla tabla;

    public CatalogoController(Tabla tabla) {
        this.tabla = tabla;
    }

    // ---- Roles (solo lectura)

    @GetMapping("/roles")
    public List<Map<String, Object>> roles() {
        return tabla.listar("roles");
    }

    // ---- Categorías

    @GetMapping("/categorias")
    public List<Map<String, Object>> categorias() {
        return tabla.listar("categorias");
    }

    @PostMapping("/categorias")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.ALMACEN)
    public Map<String, Object> crearCategoria(@Valid @RequestBody CategoriaDatos d) {
        return tabla.guardar("categorias", null, d.valores());
    }

    @PutMapping("/categorias/{id}")
    @PreAuthorize(Roles.ALMACEN)
    public Map<String, Object> editarCategoria(@PathVariable long id, @Valid @RequestBody CategoriaDatos d) {
        return tabla.guardar("categorias", id, d.valores());
    }

    @PatchMapping("/categorias/{id}/activo")
    @PreAuthorize(Roles.ALMACEN)
    public Map<String, Object> alternarCategoria(@PathVariable long id) {
        return tabla.alternarActivo("categorias", id);
    }

    // ---- Proveedores

    @GetMapping("/proveedores")
    @PreAuthorize(Roles.ALMACEN)
    public List<Map<String, Object>> proveedores() {
        return tabla.listar("proveedores");
    }

    @PostMapping("/proveedores")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.ALMACEN)
    public Map<String, Object> crearProveedor(@Valid @RequestBody ProveedorDatos d) {
        return tabla.guardar("proveedores", null, d.valores());
    }

    @PutMapping("/proveedores/{id}")
    @PreAuthorize(Roles.ALMACEN)
    public Map<String, Object> editarProveedor(@PathVariable long id, @Valid @RequestBody ProveedorDatos d) {
        return tabla.guardar("proveedores", id, d.valores());
    }

    @PatchMapping("/proveedores/{id}/activo")
    @PreAuthorize(Roles.ALMACEN)
    public Map<String, Object> alternarProveedor(@PathVariable long id) {
        return tabla.alternarActivo("proveedores", id);
    }

    // ---- Clientes

    @GetMapping("/clientes")
    @PreAuthorize(Roles.CAJA)
    public List<Map<String, Object>> clientes() {
        return tabla.listar("clientes");
    }

    @PostMapping("/clientes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.CAJA)
    public Map<String, Object> crearCliente(@Valid @RequestBody ClienteDatos d) {
        return tabla.guardar("clientes", null, d.valores());
    }

    @PutMapping("/clientes/{id}")
    @PreAuthorize(Roles.CAJA)
    public Map<String, Object> editarCliente(@PathVariable long id, @Valid @RequestBody ClienteDatos d) {
        return tabla.guardar("clientes", id, d.valores());
    }

    @PatchMapping("/clientes/{id}/activo")
    @PreAuthorize(Roles.CAJA)
    public Map<String, Object> alternarCliente(@PathVariable long id) {
        return tabla.alternarActivo("clientes", id);
    }

    // ---- Cajas

    @GetMapping("/cajas")
    public List<Map<String, Object>> cajas() {
        return tabla.listar("cajas");
    }

    @PostMapping("/cajas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.ADMIN)
    public Map<String, Object> crearCaja(@Valid @RequestBody CajaDatos d) {
        return tabla.guardar("cajas", null, d.valores());
    }

    @PutMapping("/cajas/{id}")
    @PreAuthorize(Roles.ADMIN)
    public Map<String, Object> editarCaja(@PathVariable long id, @Valid @RequestBody CajaDatos d) {
        return tabla.guardar("cajas", id, d.valores());
    }

    @PatchMapping("/cajas/{id}/activo")
    @PreAuthorize(Roles.ADMIN)
    public Map<String, Object> alternarCaja(@PathVariable long id) {
        return tabla.alternarActivo("cajas", id);
    }
}
