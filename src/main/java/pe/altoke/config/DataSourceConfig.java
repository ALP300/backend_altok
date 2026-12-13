package pe.altoke.config;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Render entrega la conexión como postgresql://usuario:clave@host/bd; JDBC necesita otro formato. */
@Configuration
public class DataSourceConfig {

    record Conexion(String jdbcUrl, String usuario, String clave) {
    }

    @Bean
    HikariDataSource dataSource(AltokeProperties props) {
        Conexion c = resolver(props.databaseUrl(), props.databaseUser(), props.databasePassword());
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl(c.jdbcUrl());
        ds.setUsername(c.usuario());
        ds.setPassword(c.clave());
        ds.setMaximumPoolSize(10);
        return ds;
    }

    static Conexion resolver(String url, String usuario, String clave) {
        if (url.startsWith("jdbc:")) {
            return new Conexion(url, usuario, clave);
        }
        URI uri = URI.create(url.trim());
        String credenciales = uri.getRawUserInfo();
        if (credenciales == null || uri.getHost() == null) {
            throw new IllegalStateException("DATABASE_URL debe tener la forma postgresql://usuario:clave@host:puerto/bd");
        }
        String[] partes = credenciales.split(":", 2);
        int puerto = uri.getPort() == -1 ? 5432 : uri.getPort();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        return new Conexion(
                "jdbc:postgresql://" + uri.getHost() + ":" + puerto + uri.getRawPath() + query,
                decodificar(partes[0]),
                partes.length > 1 ? decodificar(partes[1]) : "");
    }

    private static String decodificar(String valor) {
        return URLDecoder.decode(valor.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
