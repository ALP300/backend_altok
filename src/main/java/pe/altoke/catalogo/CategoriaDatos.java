package pe.altoke.catalogo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pe.altoke.comun.Valores;

public record CategoriaDatos(@NotBlank @Size(min = 2, max = 80) String nombre, String descripcion, Boolean activo) {

    Valores valores() {
        return new Valores().con("nombre", nombre).con("descripcion", descripcion).siHay("activo", activo);
    }
}
