package pe.altoke;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Prueba la API por HTTP contra un PostgreSQL real con los datos semilla. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiTest {
    private static final String CLAVE = "clave-de-prueba";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static EmbeddedPostgres pg;

    @LocalServerPort
    int puerto;
    @Autowired
    JdbcClient db;
    @Autowired
    Flyway flyway;

    private final Map<String, String> tokens = new HashMap<>();

    record Respuesta(int status, JsonNode json) {
        String mensaje() {
            return json.get("message").asString();
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry r) throws IOException {
        pg = EmbeddedPostgres.builder().start();
        // Mismo formato de URL que entrega Render
        r.add("altoke.database-url", () -> "postgresql://postgres:postgres@localhost:" + pg.getPort() + "/postgres");
        r.add("altoke.jwt-secret", () -> "secreto-solo-para-pruebas-de-32-caracteres-o-mas");
        r.add("altoke.password-inicial", () -> CLAVE);
    }

    /** Tras cada prueba, el stock de cada producto debe coincidir con su último movimiento de kardex. */
    @AfterEach
    void kardexCuadrado() {
        assertThat(db.sql("""
                SELECT p.nombre FROM productos p
                JOIN LATERAL (SELECT stock_nuevo FROM movimientos_inventario m WHERE m.producto_id = p.id
                              ORDER BY fecha_movimiento DESC, id DESC LIMIT 1) k ON TRUE
                WHERE k.stock_nuevo <> p.stock_actual""").query(String.class).list()).isEmpty();
    }

    @Test
    void loginYSesion() throws Exception {
        Respuesta ok = llamar("POST", "/auth/login", null, Map.of("username", "admin.altoke", "password", CLAVE));
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.json().get("usuario").get("rol").asString()).isEqualTo("ADMIN");
        assertThat(ok.json().toString()).doesNotContain("password");

        Respuesta mala = llamar("POST", "/auth/login", null, Map.of("username", "admin.altoke", "password", "otra"));
        assertThat(mala.status()).isEqualTo(401);
        assertThat(mala.mensaje()).isEqualTo("Usuario o contraseña incorrectos");
        assertThat(llamar("GET", "/productos", null, null).status()).isEqualTo(401);
        assertThat(llamar("GET", "/productos", "token.falso.x", null).status()).isEqualTo(401);
        assertThat(llamar("GET", "/salud", null, null).status()).isEqualTo(200);
        assertThat(como("admin.altoke", "GET", "/no-existe", null).status()).isEqualTo(404);
    }

    @Test
    void permisosPorRol() throws Exception {
        assertThat(como("cajero1", "GET", "/usuarios", null).status()).isEqualTo(403);
        assertThat(como("cajero1", "GET", "/compras", null).status()).isEqualTo(403);
        assertThat(como("cajero1", "POST", "/ventas/1/anular", null).status()).isEqualTo(403);
        assertThat(como("almacen1", "GET", "/ventas", null).status()).isEqualTo(403);
        assertThat(como("sup.lucia", "GET", "/usuarios", null).status()).isEqualTo(403);
        assertThat(como("almacen1", "GET", "/compras", null).status()).isEqualTo(200);
        assertThat(como("admin.altoke", "GET", "/usuarios", null).status()).isEqualTo(200);
    }

    @Test
    void datosTieneLaFormaDelFrontend() throws Exception {
        JsonNode admin = como("admin.altoke", "GET", "/datos", null).json();
        assertThat(admin.propertyNames()).containsExactlyInAnyOrder("roles", "usuarios", "categorias", "productos", "proveedores",
                "clientes", "cajas", "turnos_caja", "ventas", "compras", "movimientos_inventario");
        assertThat(admin.get("ventas").get(0).get("detalle").size()).isPositive();
        assertThat(admin.get("productos").get(0).get("precio_venta").isNumber()).isTrue();
        assertThat(admin.get("ventas").get(0).get("fecha_venta").asString()).startsWith("20");
        assertThat(admin.toString()).doesNotContain("password");

        JsonNode cajero = como("cajero1", "GET", "/datos", null).json();
        assertThat(cajero.get("proveedores").size()).isZero();
        assertThat(cajero.get("usuarios").get(0).has("email")).isFalse();
        assertThat(como("almacen1", "GET", "/datos", null).status()).isEqualTo(200);
        assertThat(como("cajero1", "GET", "/dashboard", null).json().get("stock_bajo").size()).isPositive();
    }

    @Test
    void ventaCompletaYAnulacion() throws Exception {
        long p1 = producto(10, "3.50", true);
        long p2 = producto(10, "2.00", false);
        long turno = como("cajero1", "GET", "/turnos-caja/abierto", null).json().get("id").asLong();
        double antes = efectivo(turno);

        Map<String, Object> venta = venta("BOLETA", "EFECTIVO", 20, item(p1, 1), item(p2, 2), item(p1, 1));
        Respuesta r = como("cajero1", "POST", "/ventas", venta);
        assertThat(r.status()).isEqualTo(201);
        JsonNode v = r.json();
        assertThat(v.get("total").asDouble()).isEqualTo(11.00);
        assertThat(v.get("subtotal").asDouble()).isEqualTo(9.93); // 7.00/1.18 = 5.93, más 4.00 sin IGV
        assertThat(v.get("igv").asDouble()).isEqualTo(1.07);
        assertThat(v.get("vuelto").asDouble()).isEqualTo(9.00);
        assertThat(v.get("numero_correlativo").asString()).hasSize(8);
        assertThat(v.get("detalle").size()).isEqualTo(2);
        assertThat(stock(p1)).isEqualTo(8);
        assertThat(efectivo(turno)).isEqualTo(antes + 11.00);

        String anular = "/ventas/" + v.get("id").asLong() + "/anular";
        Respuesta a = como("sup.lucia", "POST", anular, Map.of("motivo", "Prueba"));
        assertThat(a.json().get("estado").asString()).isEqualTo("ANULADA");
        assertThat(stock(p1)).isEqualTo(10);
        assertThat(efectivo(turno)).isEqualTo(antes);
        assertThat(como("sup.lucia", "POST", anular, null).status()).isEqualTo(409);
    }

    @Test
    void ventasInvalidasNoDejanRastro() throws Exception {
        long p = producto(3, "5.00", true);
        long ventas = contar("ventas");
        assertThat(como("cajero1", "POST", "/ventas", venta("BOLETA", "YAPE", null, item(p, 4))).mensaje())
                .contains("Stock insuficiente").contains("disponible 3");
        assertThat(como("cajero1", "POST", "/ventas", venta("BOLETA", "EFECTIVO", 4, item(p, 1))).status()).isEqualTo(400);
        assertThat(como("cajero1", "POST", "/ventas", venta("FACTURA", "YAPE", null, item(p, 1))).mensaje()).contains("RUC");
        assertThat(como("cajero1", "POST", "/ventas", venta("BOLETA", "YAPE", null, item(p, 0))).status()).isEqualTo(400);
        assertThat(como("cajero1", "POST", "/ventas", venta("BOLETA", "YAPE", null)).status()).isEqualTo(400);
        assertThat(como("sup.lucia", "POST", "/ventas", venta("BOLETA", "YAPE", null, item(p, 1))).mensaje())
                .contains("abrir un turno");
        assertThat(contar("ventas")).isEqualTo(ventas);
        assertThat(stock(p)).isEqualTo(3);
    }

    @Test
    void ventasSimultaneasNoSobrevendenNiRepitenNumero() throws Exception {
        long p = producto(10, "1.00", true);
        // Dos cajas vendiendo a la vez: cajero1 ya tiene turno y el administrador abre otro
        String caja = "CJ-" + UUID.randomUUID().toString().substring(0, 8);
        long cajaId = como("admin.altoke", "POST", "/cajas", Map.of("codigo", caja, "nombre", "Caja de prueba")).json().get("id").asLong();
        long turno = como("admin.altoke", "POST", "/turnos-caja", Map.of("caja_id", cajaId, "monto_inicial", 0)).json().get("id").asLong();
        como("cajero1", "GET", "/auth/me", null);

        List<Callable<Respuesta>> tareas = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            String quien = i % 2 == 0 ? "cajero1" : "admin.altoke";
            tareas.add(() -> como(quien, "POST", "/ventas", venta("TICKET", "PLIN", null, item(p, 1))));
        }
        Set<String> numeros = new HashSet<>();
        int rechazadas = 0;
        try (var hilos = Executors.newFixedThreadPool(12)) {
            for (var f : hilos.invokeAll(tareas)) {
                Respuesta r = f.get();
                if (r.status() == 201) {
                    numeros.add(r.json().get("numero_correlativo").asString());
                } else {
                    assertThat(r.status()).isEqualTo(409);
                    rechazadas++;
                }
            }
        }
        assertThat(numeros).hasSize(10);
        assertThat(rechazadas).isEqualTo(14);
        assertThat(stock(p)).isZero();
        assertThat(como("admin.altoke", "POST", "/turnos-caja/" + turno + "/cerrar", Map.of("monto_real_cierre", 0)).status()).isEqualTo(200);
    }

    @Test
    void turnoAperturaYArqueo() throws Exception {
        assertThat(como("cajero1", "POST", "/turnos-caja", Map.of("caja_id", 2, "monto_inicial", 50)).mensaje())
                .isEqualTo("Ya tienes un turno abierto");
        Respuesta abierto = como("sup.lucia", "POST", "/turnos-caja", Map.of("caja_id", 2, "monto_inicial", 100));
        assertThat(abierto.status()).isEqualTo(201);
        String cerrar = "/turnos-caja/" + abierto.json().get("id").asLong() + "/cerrar";
        assertThat(como("cajero1", "POST", cerrar, Map.of("monto_real_cierre", 1)).status()).isEqualTo(403);

        long p = producto(5, "4.00", true);
        como("sup.lucia", "POST", "/ventas", venta("TICKET", "EFECTIVO", 4, item(p, 1)));
        JsonNode c = como("sup.lucia", "POST", cerrar, Map.of("monto_real_cierre", 103.5)).json();
        assertThat(c.get("monto_esperado_cierre").asDouble()).isEqualTo(104.0);
        assertThat(c.get("diferencia").asDouble()).isEqualTo(-0.5);
        assertThat(como("sup.lucia", "POST", cerrar, Map.of("monto_real_cierre", 1)).status()).isEqualTo(409);
        assertThat(como("sup.lucia", "GET", "/turnos-caja/abierto", null).status()).isEqualTo(204);
    }

    @Test
    void compraPendienteRecibidaYAnulada() throws Exception {
        long p = producto(1, "9.00", true);
        Map<String, Object> compra = new HashMap<>(Map.of("proveedor_id", 1, "tipo_comprobante", "FACTURA", "serie", "F9",
                "numero_comprobante", UUID.randomUUID().toString().substring(0, 12),
                "items", List.of(Map.of("producto_id", p, "cantidad", 10, "costo_unitario", 2.5),
                        Map.of("producto_id", p, "cantidad", 2, "costo_unitario", 2.5))));
        JsonNode c = como("almacen1", "POST", "/compras", compra).json();
        assertThat(c.get("estado").asString()).isEqualTo("PENDIENTE");
        assertThat(c.get("total").asDouble()).isEqualTo(35.40);
        assertThat(stock(p)).isEqualTo(1);
        assertThat(como("almacen1", "POST", "/compras", compra).status()).isEqualTo(409);

        String ruta = "/compras/" + c.get("id").asLong();
        assertThat(como("almacen1", "POST", ruta + "/recibir", null).json().get("estado").asString()).isEqualTo("RECIBIDA");
        assertThat(stock(p)).isEqualTo(13);
        assertThat(db.sql("SELECT precio_compra FROM productos WHERE id = ?").param(p).query(Double.class).single()).isEqualTo(2.5);
        assertThat(como("almacen1", "POST", ruta + "/recibir", null).status()).isEqualTo(409);
        assertThat(como("almacen1", "POST", ruta + "/anular", null).status()).isEqualTo(409);

        compra.put("numero_comprobante", "OTRA-" + p);
        compra.put("recibida", true);
        assertThat(como("almacen1", "POST", "/compras", compra).json().get("estado").asString()).isEqualTo("RECIBIDA");
        assertThat(stock(p)).isEqualTo(25);
    }

    @Test
    void inventarioYFichaDeProducto() throws Exception {
        long p = producto(10, "5.00", true);
        Map<String, Object> merma = Map.of("producto_id", p, "tipo", "MERMA", "cantidad", 3, "motivo", "Roto");
        assertThat(como("almacen1", "POST", "/movimientos-inventario", merma).json().get("stock_nuevo").asInt()).isEqualTo(7);

        Map<String, Object> ficha = new HashMap<>(datosProducto(9, "6.00", true));
        assertThat(como("almacen1", "PUT", "/productos/" + p, ficha).json().get("stock_actual").asInt()).isEqualTo(9);
        assertThat(como("almacen1", "GET", "/movimientos-inventario?producto_id=" + p, null).json().size()).isEqualTo(3);

        assertThat(como("almacen1", "PATCH", "/productos/" + p + "/activo", null).json().get("activo").asBoolean()).isFalse();
        assertThat(como("cajero1", "POST", "/ventas", venta("TICKET", "YAPE", null, item(p, 1))).mensaje()).contains("desactivado");
        assertThat(como("almacen1", "PUT", "/productos/999999", ficha).status()).isIn(404, 409);
    }

    @Test
    void clientesYProveedores() throws Exception {
        Map<String, Object> cliente = Map.of("tipo_cliente", "REGISTRADO", "tipo_documento", "DNI",
                "numero_documento", "45891234", "nombre_completo", "Repetido", "email", "");
        assertThat(como("cajero1", "POST", "/clientes", cliente).mensaje()).isEqualTo("Ya existe un cliente con ese documento");
        Map<String, Object> nuevo = new HashMap<>(cliente);
        nuevo.put("numero_documento", "10203040");
        Respuesta r = como("cajero1", "POST", "/clientes", nuevo);
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.json().get("email").isNull()).isTrue();
        nuevo.put("numero_documento", "123");
        assertThat(como("cajero1", "POST", "/clientes", nuevo).status()).isEqualTo(400);
        assertThat(como("almacen1", "POST", "/proveedores", Map.of("ruc", "123", "razon_social", "X1")).mensaje()).contains("11 dígitos");
    }

    @Test
    void usuarioDesactivadoPierdeElAccesoAlInstante() throws Exception {
        String nombre = "u" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> datos = new HashMap<>(Map.of("rol_id", 3, "username", nombre, "email", nombre + "@altoke.pe",
                "nombre_completo", "Usuario Prueba"));
        assertThat(como("admin.altoke", "POST", "/usuarios", datos).mensaje()).contains("password");
        datos.put("password", CLAVE);
        long id = como("admin.altoke", "POST", "/usuarios", datos).json().get("id").asLong();
        Respuesta detalle = como("admin.altoke", "GET", "/usuarios/" + id, null);
        assertThat(detalle.status()).isEqualTo(200);
        assertThat(detalle.json().get("username").asString()).isEqualTo(nombre);
        assertThat(detalle.json().toString()).doesNotContain("password");
        assertThat(como("admin.altoke", "GET", "/usuarios/999999", null).status()).isEqualTo(404);
        assertThat(como("cajero1", "GET", "/usuarios/" + id, null).status()).isEqualTo(403);
        assertThat(como(nombre, "GET", "/auth/me", null).status()).isEqualTo(200);
        assertThat(como("admin.altoke", "PATCH", "/usuarios/" + id + "/activo", null).status()).isEqualTo(200);
        assertThat(como(nombre, "GET", "/auth/me", null).status()).isEqualTo(401);
        assertThat(como("admin.altoke", "PATCH", "/usuarios/1/activo", null).status()).isEqualTo(400);
    }

    @Test
    void cambioDePassword() throws Exception {
        assertThat(como("almacen1", "PUT", "/auth/password", Map.of("actual", "mala", "nueva", "nueva-clave-1")).status()).isEqualTo(400);
        assertThat(como("almacen1", "PUT", "/auth/password", Map.of("actual", CLAVE, "nueva", "nueva-clave-1")).status()).isEqualTo(204);
        assertThat(como("almacen1", "PUT", "/auth/password", Map.of("actual", "nueva-clave-1", "nueva", CLAVE)).status()).isEqualTo(204);
    }

    @Test
    void corsSoloParaElFrontend() throws Exception {
        assertThat(preflight("https://frontend-alltoke.onrender.com")).isEqualTo(200);
        assertThat(preflight("https://otro-sitio.com")).isEqualTo(403);
    }

    /** Caso de una BD donde ya se ejecutó db_altoke.sql a mano, antes de usar este backend. */
    @Test
    void migrarSobreUnaBaseYaCargadaNoDuplica() {
        List<Long> antes = conteos();
        db.sql("DROP TABLE flyway_schema_history").update();
        flyway.migrate();
        assertThat(conteos()).isEqualTo(antes);
    }

    @Test
    void swaggerYOpenApi() throws Exception {
        HttpResponse<String> ui = HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/swagger-ui/index.html")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(ui.statusCode()).isEqualTo(200);
        assertThat(ui.body()).contains("Swagger UI");

        HttpResponse<String> specRes = HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/v3/api-docs")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(specRes.statusCode()).isEqualTo(200);
        JsonNode spec = JSON.readTree(specRes.body());
        assertThat(spec.get("info").get("title").asString()).isEqualTo("Al Toke API");
        assertThat(spec.get("components").get("securitySchemes").has("bearerAuth")).isTrue();
        assertThat(spec.get("paths").has("/api/auth/login")).isTrue();
        assertThat(spec.get("paths").has("/api/productos")).isTrue();
        // Los esquemas deben reflejar SNAKE_CASE y no exponer el parámetro @AuthenticationPrincipal
        JsonNode productoProps = spec.get("components").get("schemas").get("ProductoDatos").get("properties");
        assertThat(productoProps.has("categoria_id")).isTrue();
        assertThat(productoProps.has("codigo_barras")).isTrue();
        assertThat(spec.get("paths").get("/api/auth/me").get("get").has("parameters")).isFalse();
    }

    // ---- Utilidades

    private List<Long> conteos() {
        return List.of("roles", "usuarios", "productos", "compras", "detalle_compras", "clientes", "turnos_caja", "ventas",
                "detalle_ventas", "movimientos_inventario").stream().map(this::contar).toList();
    }

    private long contar(String tabla) {
        return db.sql("SELECT COUNT(*) FROM " + tabla).query(Long.class).single();
    }

    private int stock(long id) {
        return db.sql("SELECT stock_actual FROM productos WHERE id = ?").param(id).query(Integer.class).single();
    }

    private double efectivo(long turno) {
        return db.sql("SELECT total_ventas_efectivo FROM turnos_caja WHERE id = ?").param(turno).query(Double.class).single();
    }

    private long producto(int stock, String precio, boolean igv) throws Exception {
        Respuesta r = como("almacen1", "POST", "/productos", datosProducto(stock, precio, igv));
        assertThat(r.status()).isEqualTo(201);
        return r.json().get("id").asLong();
    }

    private static Map<String, Object> datosProducto(int stock, String precio, boolean igv) {
        return Map.of("categoria_id", 1, "codigo_barras", UUID.randomUUID().toString(), "nombre", "Producto de prueba",
                "precio_venta", Double.valueOf(precio), "stock_actual", stock, "afecto_igv", igv);
    }

    private static Map<String, Object> item(long producto, int cantidad) {
        // El precio enviado se ignora a propósito: manda el de la base de datos
        return Map.of("producto_id", producto, "cantidad", cantidad, "precio_unitario", 0.01);
    }

    @SafeVarargs
    private static Map<String, Object> venta(String tipo, String metodo, Number recibido, Map<String, Object>... items) {
        Map<String, Object> v = new HashMap<>();
        v.put("tipo_comprobante", tipo);
        v.put("metodo_pago", metodo);
        v.put("monto_recibido", recibido);
        v.put("items", List.of(items));
        return v;
    }

    private synchronized String token(String usuario) throws Exception {
        if (!tokens.containsKey(usuario)) {
            Respuesta r = llamar("POST", "/auth/login", null, Map.of("username", usuario, "password", CLAVE));
            assertThat(r.status()).isEqualTo(200);
            tokens.put(usuario, r.json().get("token").asString());
        }
        return tokens.get(usuario);
    }

    private Respuesta como(String usuario, String metodo, String ruta, Object cuerpo) throws Exception {
        return llamar(metodo, ruta, token(usuario), cuerpo);
    }

    private Respuesta llamar(String metodo, String ruta, String token, Object cuerpo) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/api" + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(cuerpo)));
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> res = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return new Respuesta(res.statusCode(), res.body().isBlank() ? null : JSON.readTree(res.body()));
    }

    private int preflight(String origen) throws Exception {
        // HttpClient no deja enviar Origin; se usa un socket para simular al navegador
        try (var s = new java.net.Socket("localhost", puerto)) {
            s.getOutputStream().write(("OPTIONS /api/ventas HTTP/1.1\r\nHost: localhost\r\nOrigin: " + origen
                    + "\r\nAccess-Control-Request-Method: POST\r\nAccess-Control-Request-Headers: authorization,content-type"
                    + "\r\nConnection: close\r\n\r\n").getBytes());
            return Integer.parseInt(new String(s.getInputStream().readAllBytes()).split(" ")[1]);
        }
    }
}
