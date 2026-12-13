package pe.altoke.auth;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import pe.altoke.config.AltokeProperties;

/**
 * Los hashes de los usuarios semilla son de ejemplo y no abren con ninguna contraseña. Si se define
 * ALTOKE_PASSWORD_INICIAL, se asigna a los usuarios que aún conservan uno de esos hashes.
 * Nunca toca a quien ya tiene una contraseña real.
 */
@Component
class PasswordInicial implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(PasswordInicial.class);

    private static final List<String> HASHES_DE_EJEMPLO = List.of(
            "$2b$12$LQv3c1yqBWVHxkd0LHAkCOYz6TtxMQJqhN8/X4.V1nJ3oV2fK5fKe",
            "$2b$12$8K1p/a0dL1LXMIgoEDFrwOfMQJqhN8/X4.V1nJ3oV2fK5fKe99812",
            "$2b$12$9X2q/b1eM2MYNJhpFEGsxPgNRKriO9/Y5.W2oK4pW3gL6gLf00923",
            "$2b$12$7J0o/z9cK0KWLHfnDCEqvNeLPJpgM7/W3.U0mI2nU1eJ4eJd88701");

    private final JdbcClient db;
    private final PasswordEncoder encoder;
    private final AltokeProperties props;

    PasswordInicial(JdbcClient db, PasswordEncoder encoder, AltokeProperties props) {
        this.db = db;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        long pendientes = db.sql("SELECT COUNT(*) FROM usuarios WHERE password_hash IN (:hashes)")
                .param("hashes", HASHES_DE_EJEMPLO).query(Long.class).single();
        if (pendientes == 0) {
            return;
        }
        String clave = props.passwordInicial();
        if (clave == null || clave.isBlank()) {
            log.warn("{} usuario(s) semilla no pueden iniciar sesión: define ALTOKE_PASSWORD_INICIAL", pendientes);
            return;
        }
        if (clave.length() < 8) {
            throw new IllegalStateException("ALTOKE_PASSWORD_INICIAL debe tener al menos 8 caracteres");
        }
        db.sql("UPDATE usuarios SET password_hash = :h WHERE password_hash IN (:hashes)")
                .param("h", encoder.encode(clave)).param("hashes", HASHES_DE_EJEMPLO).update();
        log.info("Contraseña inicial asignada a {} usuario(s) semilla; cada uno debe cambiarla", pendientes);
    }
}
