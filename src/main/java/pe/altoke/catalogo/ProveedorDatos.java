package pe.altoke.catalogo;

import jakarta.validation.constraints.*;
import pe.altoke.comun.Valores;

public record ProveedorDatos(
        @NotNull @Pattern(regexp = "\\d{11}", message = "debe tener 11 dígitos") String ruc,
        @NotBlank @Size(min = 2, max = 150) String razonSocial,
        @Size(max = 150) String nombreComercial,
        @Size(max = 120) String contactoNombre,
        @Size(max = 20) String telefono,
        @Email @Size(max = 120) String email,
        String direccion,
        Boolean activo) {

    Valores valores() {
        return new Valores()
                .con("ruc", ruc)
                .con("razon_social", razonSocial)
                .con("nombre_comercial", nombreComercial)
                .con("contacto_nombre", contactoNombre)
                .con("telefono", telefono)
                .con("email", email)
                .con("direccion", direccion)
                .siHay("activo", activo);
    }
}
