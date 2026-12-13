package pe.altoke.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("altoke")
public record AltokeProperties(
        String databaseUrl,
        String databaseUser,
        String databasePassword,
        String jwtSecret,
        int jwtHoras,
        List<String> corsOrigins,
        String passwordInicial) {
}
