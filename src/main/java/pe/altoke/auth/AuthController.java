package pe.altoke.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.*;
import pe.altoke.comun.ApiException;
import pe.altoke.config.AltokeProperties;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticación", description = "Inicio de sesión, perfil actual y cambio de contraseña")
public class AuthController {

    public record Login(@NotBlank String username, @NotBlank @Size(max = 72) String password) {
    }

    public record CambioPassword(@NotBlank @Size(max = 72) String actual, @NotNull @Size(min = 8, max = 72) String nueva) {
    }

    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final AltokeProperties props;
    private final String hashSenuelo;

    public AuthController(UsuarioRepositorio usuarios, PasswordEncoder encoder, JwtEncoder jwt, AltokeProperties props) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.hashSenuelo = encoder.encode("usuario-inexistente");
    }

    @PostMapping("/login")
    @Operation(summary = "Iniciar sesión y obtener token JWT")
    @SecurityRequirements
    public Map<String, Object> login(@Valid @RequestBody Login datos) {
        var credencial = usuarios.credencial(datos.username().trim());
        // Se compara siempre contra un hash para que el tiempo de respuesta no revele qué usuarios existen
        String hash = credencial.map(UsuarioRepositorio.Credencial::passwordHash).orElse(hashSenuelo);
        if (!encoder.matches(datos.password(), hash) || credencial.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos");
        }
        long id = credencial.get().id();
        usuarios.registrarAcceso(id);
        Instant ahora = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(String.valueOf(id))
                .issuedAt(ahora)
                .expiresAt(ahora.plus(props.jwtHoras(), ChronoUnit.HOURS))
                .build();
        var cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwt.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
        return Map.of("token", token, "usuario", usuarios.obtener(id));
    }

    @GetMapping("/me")
    @Operation(summary = "Obtener perfil del usuario autenticado")
    public Map<String, Object> yo(@AuthenticationPrincipal UsuarioActual yo) {
        return usuarios.obtener(yo.id());
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cambiar la contraseña del usuario autenticado")
    public void cambiarPassword(@AuthenticationPrincipal UsuarioActual yo, @Valid @RequestBody CambioPassword datos) {
        String hash = usuarios.credencial(yo.username()).orElseThrow().passwordHash();
        if (!encoder.matches(datos.actual(), hash)) {
            throw ApiException.invalido("La contraseña actual no es correcta");
        }
        usuarios.cambiarPassword(yo.id(), encoder.encode(datos.nueva()));
    }
}
