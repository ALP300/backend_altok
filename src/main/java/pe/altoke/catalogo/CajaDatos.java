package pe.altoke.catalogo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pe.altoke.comun.Valores;

public record CajaDatos(
        @NotBlank @Size(min = 2, max = 20) String codigo,
        @NotBlank @Size(min = 2, max = 60) String nombre,
        @Size(max = 100) String ubicacion,
        Boolean activo) {

    Valores valores() {
        return new Valores().con("codigo", codigo).con("nombre", nombre).con("ubicacion", ubicacion).siHay("activo", activo);
    }
}
