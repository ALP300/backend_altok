package pe.altoke.catalogo;

import jakarta.validation.constraints.*;
import pe.altoke.comun.ApiException;
import pe.altoke.comun.Valores;

public record ClienteDatos(
        @NotNull @Pattern(regexp = "OCASIONAL|REGISTRADO") String tipoCliente,
        @NotNull @Pattern(regexp = "SIN_DOC|DNI|RUC|CE|PASAPORTE") String tipoDocumento,
        @Size(max = 20) String numeroDocumento,
        @NotBlank @Size(min = 2, max = 150) String nombreCompleto,
        @Size(max = 20) String telefono,
        @Email @Size(max = 120) String email,
        String direccion,
        @PositiveOrZero Integer puntosFidelidad,
        Boolean activo) {

    Valores valores() {
        return new Valores()
                .con("tipo_cliente", tipoCliente)
                .con("tipo_documento", tipoDocumento)
                .con("numero_documento", documento())
                .con("nombre_completo", nombreCompleto)
                .con("telefono", telefono)
                .con("email", email)
                .con("direccion", direccion)
                .siHay("puntos_fidelidad", puntosFidelidad)
                .siHay("activo", activo);
    }

    private String documento() {
        if (tipoDocumento.equals("SIN_DOC")) {
            return null;
        }
        String doc = numeroDocumento == null ? "" : numeroDocumento.trim();
        boolean valido = switch (tipoDocumento) {
            case "DNI" -> doc.matches("\\d{8}");
            case "RUC" -> doc.matches("\\d{11}");
            default -> doc.length() >= 6;
        };
        if (!valido) {
            throw ApiException.invalido("Número de documento no válido: DNI 8 dígitos, RUC 11 dígitos, otros mínimo 6 caracteres");
        }
        return doc;
    }
}
