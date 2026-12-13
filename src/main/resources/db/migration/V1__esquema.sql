-- Esquema de db_altoke (idempotente). Origen: script db_altoke.sql, secciones 1 a 9.
-- Flyway lo ejecuta dentro de una transacción, por eso no lleva BEGIN/COMMIT.

CREATE OR REPLACE FUNCTION fn_actualizar_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------- Roles y usuarios
CREATE TABLE IF NOT EXISTS roles (
    id          BIGSERIAL PRIMARY KEY,
    codigo      VARCHAR(30)  NOT NULL UNIQUE,
    nombre      VARCHAR(60)  NOT NULL,
    descripcion TEXT,
    activo      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_roles_codigo_valido CHECK (codigo = UPPER(TRIM(codigo)) AND LENGTH(TRIM(codigo)) >= 2),
    CONSTRAINT chk_roles_nombre_valido CHECK (LENGTH(TRIM(nombre)) >= 2)
);
COMMENT ON TABLE roles IS 'Catálogo de roles de acceso para los usuarios del sistema POS e inventario.';

CREATE TABLE IF NOT EXISTS usuarios (
    id               BIGSERIAL PRIMARY KEY,
    rol_id           BIGINT       NOT NULL,
    username         VARCHAR(50)  NOT NULL UNIQUE,
    email            VARCHAR(120) NOT NULL UNIQUE,
    password_hash    VARCHAR(255) NOT NULL,
    nombre_completo  VARCHAR(120) NOT NULL,
    dni              VARCHAR(15)  UNIQUE,
    telefono         VARCHAR(20),
    activo           BOOLEAN      NOT NULL DEFAULT TRUE,
    ultimo_acceso_at TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_usuarios_rol FOREIGN KEY (rol_id) REFERENCES roles(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_usuarios_username_valido CHECK (LENGTH(TRIM(username)) >= 3 AND username !~ '\s'),
    CONSTRAINT chk_usuarios_email_valido CHECK (email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_usuarios_password_hash CHECK (LENGTH(TRIM(password_hash)) >= 20),
    CONSTRAINT chk_usuarios_nombre_valido CHECK (LENGTH(TRIM(nombre_completo)) >= 2),
    CONSTRAINT chk_usuarios_dni_valido CHECK (dni IS NULL OR dni ~ '^[0-9]{8,15}$')
);
COMMENT ON TABLE usuarios IS 'Usuarios del sistema (administradores, cajeros, almaceneros) con credenciales seguras.';
COMMENT ON COLUMN usuarios.password_hash IS 'Hash criptográfico de la contraseña (bcrypt/argon2); nunca texto plano.';
CREATE INDEX IF NOT EXISTS idx_usuarios_rol_id ON usuarios (rol_id);
CREATE INDEX IF NOT EXISTS idx_usuarios_activo ON usuarios (activo) WHERE activo = TRUE;

-- ---------------------------------------------------------------- Catálogo
CREATE TABLE IF NOT EXISTS categorias (
    id          BIGSERIAL PRIMARY KEY,
    nombre      VARCHAR(80) NOT NULL UNIQUE,
    descripcion TEXT,
    activo      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_categorias_nombre_valido CHECK (LENGTH(TRIM(nombre)) >= 2)
);
COMMENT ON TABLE categorias IS 'Categorías para clasificar los productos de la tienda de conveniencia.';

CREATE TABLE IF NOT EXISTS productos (
    id             BIGSERIAL PRIMARY KEY,
    categoria_id   BIGINT         NOT NULL,
    codigo_barras  VARCHAR(50)    NOT NULL UNIQUE,
    sku            VARCHAR(30)    UNIQUE,
    nombre         VARCHAR(150)   NOT NULL,
    descripcion    TEXT,
    marca          VARCHAR(80),
    unidad_medida  VARCHAR(20)    NOT NULL DEFAULT 'UNIDAD',
    precio_compra  NUMERIC(12,2)  NOT NULL DEFAULT 0.00,
    precio_venta   NUMERIC(12,2)  NOT NULL,
    stock_actual   INTEGER        NOT NULL DEFAULT 0,
    stock_minimo   INTEGER        NOT NULL DEFAULT 5,
    afecto_igv     BOOLEAN        NOT NULL DEFAULT TRUE,
    activo         BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_productos_categoria FOREIGN KEY (categoria_id) REFERENCES categorias(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_productos_codigo_barras CHECK (LENGTH(TRIM(codigo_barras)) >= 4),
    CONSTRAINT chk_productos_nombre CHECK (LENGTH(TRIM(nombre)) >= 2),
    CONSTRAINT chk_productos_unidad_medida CHECK (unidad_medida IN ('UNIDAD','BOTELLA','LATA','PAQUETE','CAJA','BOLSA','KG','LITRO')),
    CONSTRAINT chk_productos_precio_compra CHECK (precio_compra >= 0),
    CONSTRAINT chk_productos_precio_venta CHECK (precio_venta > 0),
    CONSTRAINT chk_productos_stock_actual CHECK (stock_actual >= 0),
    CONSTRAINT chk_productos_stock_minimo CHECK (stock_minimo >= 0)
);
COMMENT ON TABLE productos IS 'Catálogo maestro de productos con control de stock, stock mínimo y código de barras único.';
COMMENT ON COLUMN productos.precio_compra IS 'Último costo referencial de adquisición por unidad (en moneda local).';
COMMENT ON COLUMN productos.precio_venta IS 'Precio de venta al público por unidad (incluye IGV si afecto_igv = TRUE).';
COMMENT ON COLUMN productos.afecto_igv IS 'Indica si el producto está gravado con IGV (18% en Perú).';
CREATE INDEX IF NOT EXISTS idx_productos_categoria_id ON productos (categoria_id);
CREATE INDEX IF NOT EXISTS idx_productos_nombre ON productos (LOWER(nombre));
CREATE INDEX IF NOT EXISTS idx_productos_bajo_stock ON productos (stock_actual, stock_minimo)
    WHERE stock_actual <= stock_minimo AND activo = TRUE;
CREATE INDEX IF NOT EXISTS idx_productos_activos ON productos (activo) WHERE activo = TRUE;

-- ---------------------------------------------------------------- Proveedores y compras
CREATE TABLE IF NOT EXISTS proveedores (
    id               BIGSERIAL PRIMARY KEY,
    ruc              VARCHAR(11)  NOT NULL UNIQUE,
    razon_social     VARCHAR(150) NOT NULL,
    nombre_comercial VARCHAR(150),
    contacto_nombre  VARCHAR(120),
    telefono         VARCHAR(20),
    email            VARCHAR(120),
    direccion        TEXT,
    activo           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_proveedores_ruc_valido CHECK (ruc ~ '^[0-9]{11}$'),
    CONSTRAINT chk_proveedores_razon_social CHECK (LENGTH(TRIM(razon_social)) >= 2),
    CONSTRAINT chk_proveedores_email_valido CHECK (email IS NULL OR email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$')
);
COMMENT ON TABLE proveedores IS 'Proveedores y distribuidores que abastecen de mercadería a la tienda.';
CREATE INDEX IF NOT EXISTS idx_proveedores_razon_social ON proveedores (LOWER(razon_social));

CREATE TABLE IF NOT EXISTS compras (
    id                 BIGSERIAL PRIMARY KEY,
    proveedor_id       BIGINT        NOT NULL,
    usuario_id         BIGINT        NOT NULL,
    tipo_comprobante   VARCHAR(20)   NOT NULL DEFAULT 'FACTURA',
    serie              VARCHAR(10)   NOT NULL,
    numero_comprobante VARCHAR(20)   NOT NULL,
    fecha_compra       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    subtotal           NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    igv                NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total              NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    estado             VARCHAR(20)   NOT NULL DEFAULT 'RECIBIDA',
    observaciones      TEXT,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_compras_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedores(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_compras_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT uq_compras_comprobante_proveedor UNIQUE (proveedor_id, tipo_comprobante, serie, numero_comprobante),
    CONSTRAINT chk_compras_tipo_comprobante CHECK (tipo_comprobante IN ('FACTURA','BOLETA','GUIA_REMISION','NOTA_CREDITO','OTRO')),
    CONSTRAINT chk_compras_estado CHECK (estado IN ('PENDIENTE','RECIBIDA','ANULADA')),
    CONSTRAINT chk_compras_montos_no_negativos CHECK (subtotal >= 0 AND igv >= 0 AND total >= 0),
    CONSTRAINT chk_compras_total_consistente CHECK (total = ROUND(subtotal + igv, 2))
);
COMMENT ON TABLE compras IS 'Cabecera de órdenes/comprobantes de compra de mercadería a proveedores.';
CREATE INDEX IF NOT EXISTS idx_compras_proveedor_id ON compras (proveedor_id);
CREATE INDEX IF NOT EXISTS idx_compras_usuario_id ON compras (usuario_id);
CREATE INDEX IF NOT EXISTS idx_compras_fecha_estado ON compras (fecha_compra DESC, estado);

CREATE TABLE IF NOT EXISTS detalle_compras (
    id                BIGSERIAL PRIMARY KEY,
    compra_id         BIGINT        NOT NULL,
    producto_id       BIGINT        NOT NULL,
    cantidad          INTEGER       NOT NULL,
    costo_unitario    NUMERIC(12,2) NOT NULL,
    subtotal_linea    NUMERIC(12,2) NOT NULL,
    igv_linea         NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total_linea       NUMERIC(12,2) NOT NULL,
    fecha_vencimiento DATE,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_detalle_compras_compra FOREIGN KEY (compra_id) REFERENCES compras(id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_detalle_compras_producto FOREIGN KEY (producto_id) REFERENCES productos(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT uq_detalle_compras_compra_producto UNIQUE (compra_id, producto_id),
    CONSTRAINT chk_detalle_compras_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_detalle_compras_montos CHECK (costo_unitario >= 0 AND subtotal_linea >= 0 AND igv_linea >= 0 AND total_linea >= 0),
    CONSTRAINT chk_detalle_compras_total_consistente CHECK (total_linea = ROUND(subtotal_linea + igv_linea, 2))
);
COMMENT ON TABLE detalle_compras IS 'Líneas de detalle de productos adquiridos en cada compra.';
COMMENT ON COLUMN detalle_compras.fecha_vencimiento IS 'Fecha de caducidad del lote recibido (opcional, útil para perecibles).';
CREATE INDEX IF NOT EXISTS idx_detalle_compras_producto_id ON detalle_compras (producto_id);

-- ---------------------------------------------------------------- Clientes
CREATE TABLE IF NOT EXISTS clientes (
    id                BIGSERIAL PRIMARY KEY,
    tipo_cliente      VARCHAR(20)  NOT NULL DEFAULT 'REGISTRADO',
    tipo_documento    VARCHAR(20)  NOT NULL DEFAULT 'DNI',
    numero_documento  VARCHAR(20),
    nombre_completo   VARCHAR(150) NOT NULL,
    telefono          VARCHAR(20),
    email             VARCHAR(120),
    direccion         TEXT,
    puntos_fidelidad  INTEGER      NOT NULL DEFAULT 0,
    activo            BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_clientes_tipo_cliente CHECK (tipo_cliente IN ('OCASIONAL','REGISTRADO')),
    CONSTRAINT chk_clientes_tipo_documento CHECK (tipo_documento IN ('SIN_DOC','DNI','RUC','CE','PASAPORTE')),
    CONSTRAINT chk_clientes_documento_consistente CHECK (
        (tipo_documento = 'SIN_DOC' AND numero_documento IS NULL)
        OR (tipo_documento <> 'SIN_DOC' AND numero_documento IS NOT NULL AND LENGTH(TRIM(numero_documento)) >= 6)
    ),
    CONSTRAINT chk_clientes_nombre CHECK (LENGTH(TRIM(nombre_completo)) >= 2),
    CONSTRAINT chk_clientes_email_valido CHECK (email IS NULL OR email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_clientes_puntos CHECK (puntos_fidelidad >= 0)
);
COMMENT ON TABLE clientes IS 'Clientes de la tienda: ocasionales (público general) y registrados con fidelidad o RUC.';
CREATE UNIQUE INDEX IF NOT EXISTS uq_clientes_documento ON clientes (tipo_documento, numero_documento)
    WHERE numero_documento IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_clientes_nombre ON clientes (LOWER(nombre_completo));
CREATE INDEX IF NOT EXISTS idx_clientes_tipo ON clientes (tipo_cliente);

-- ---------------------------------------------------------------- Cajas y turnos
CREATE TABLE IF NOT EXISTS cajas (
    id          BIGSERIAL PRIMARY KEY,
    codigo      VARCHAR(20)  NOT NULL UNIQUE,
    nombre      VARCHAR(60)  NOT NULL,
    ubicacion   VARCHAR(100),
    activo      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_cajas_codigo CHECK (LENGTH(TRIM(codigo)) >= 2),
    CONSTRAINT chk_cajas_nombre CHECK (LENGTH(TRIM(nombre)) >= 2)
);
COMMENT ON TABLE cajas IS 'Catálogo de cajas o terminales POS físicas disponibles en la tienda.';

CREATE TABLE IF NOT EXISTS turnos_caja (
    id                    BIGSERIAL PRIMARY KEY,
    codigo_turno          VARCHAR(30)   NOT NULL UNIQUE,
    caja_id               BIGINT        NOT NULL,
    usuario_id            BIGINT        NOT NULL,
    fecha_apertura        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    fecha_cierre          TIMESTAMPTZ,
    monto_inicial         NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total_ventas_efectivo NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total_ventas_digital  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    monto_esperado_cierre NUMERIC(12,2),
    monto_real_cierre     NUMERIC(12,2),
    diferencia            NUMERIC(12,2),
    estado                VARCHAR(20)   NOT NULL DEFAULT 'ABIERTO',
    observaciones         TEXT,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_turnos_caja_caja FOREIGN KEY (caja_id) REFERENCES cajas(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_turnos_caja_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_turnos_caja_estado CHECK (estado IN ('ABIERTO','CERRADO')),
    CONSTRAINT chk_turnos_caja_montos CHECK (
        monto_inicial >= 0 AND total_ventas_efectivo >= 0 AND total_ventas_digital >= 0
        AND (monto_esperado_cierre IS NULL OR monto_esperado_cierre >= 0)
        AND (monto_real_cierre IS NULL OR monto_real_cierre >= 0)
    ),
    CONSTRAINT chk_turnos_caja_fechas CHECK (
        (estado = 'ABIERTO' AND fecha_cierre IS NULL)
        OR (estado = 'CERRADO' AND fecha_cierre IS NOT NULL AND fecha_cierre >= fecha_apertura)
    )
);
COMMENT ON TABLE turnos_caja IS 'Control de apertura, recaudación y arqueo de cierre de caja por cajero y turno.';
COMMENT ON COLUMN turnos_caja.diferencia IS 'Diferencia entre monto_real_cierre y monto_esperado_cierre (sobrante > 0, faltante < 0).';
CREATE UNIQUE INDEX IF NOT EXISTS uq_turnos_caja_abierto_por_caja ON turnos_caja (caja_id) WHERE estado = 'ABIERTO';
CREATE UNIQUE INDEX IF NOT EXISTS uq_turnos_caja_abierto_por_usuario ON turnos_caja (usuario_id) WHERE estado = 'ABIERTO';
CREATE INDEX IF NOT EXISTS idx_turnos_caja_usuario_fecha ON turnos_caja (usuario_id, fecha_apertura DESC);

-- ---------------------------------------------------------------- Ventas
CREATE TABLE IF NOT EXISTS ventas (
    id                 BIGSERIAL PRIMARY KEY,
    turno_caja_id      BIGINT        NOT NULL,
    usuario_id         BIGINT        NOT NULL,
    cliente_id         BIGINT,
    tipo_comprobante   VARCHAR(20)   NOT NULL DEFAULT 'BOLETA',
    serie              VARCHAR(10)   NOT NULL,
    numero_correlativo VARCHAR(20)   NOT NULL,
    fecha_venta        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    metodo_pago        VARCHAR(20)   NOT NULL,
    referencia_pago    VARCHAR(80),
    tasa_igv           NUMERIC(5,4)  NOT NULL DEFAULT 0.1800,
    subtotal           NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    igv                NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    descuento          NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total              NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    monto_recibido     NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    vuelto             NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    estado             VARCHAR(20)   NOT NULL DEFAULT 'COMPLETADA',
    observaciones      TEXT,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_ventas_turno_caja FOREIGN KEY (turno_caja_id) REFERENCES turnos_caja(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_ventas_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_ventas_cliente FOREIGN KEY (cliente_id) REFERENCES clientes(id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT uq_ventas_comprobante UNIQUE (tipo_comprobante, serie, numero_correlativo),
    CONSTRAINT chk_ventas_tipo_comprobante CHECK (tipo_comprobante IN ('TICKET','BOLETA','FACTURA')),
    CONSTRAINT chk_ventas_metodo_pago CHECK (metodo_pago IN ('EFECTIVO','TARJETA','YAPE','PLIN','TRANSFERENCIA','MIXTO')),
    CONSTRAINT chk_ventas_estado CHECK (estado IN ('COMPLETADA','ANULADA')),
    CONSTRAINT chk_ventas_tasa_igv CHECK (tasa_igv >= 0 AND tasa_igv <= 1),
    CONSTRAINT chk_ventas_montos_no_negativos CHECK (
        subtotal >= 0 AND igv >= 0 AND descuento >= 0 AND total >= 0 AND monto_recibido >= 0 AND vuelto >= 0
    ),
    CONSTRAINT chk_ventas_total_consistente CHECK (total = ROUND(subtotal + igv - descuento, 2)),
    CONSTRAINT chk_ventas_pago_suficiente CHECK (estado = 'ANULADA' OR monto_recibido >= total),
    CONSTRAINT chk_ventas_vuelto_consistente CHECK (
        vuelto = CASE
            WHEN estado = 'COMPLETADA' AND monto_recibido >= total THEN ROUND(monto_recibido - total, 2)
            ELSE 0.00
        END
    )
);
COMMENT ON TABLE ventas IS 'Cabecera de ventas realizadas en caja, con método de pago, desglose de IGV y referencia al turno.';
COMMENT ON COLUMN ventas.cliente_id IS 'Cliente asociado (NULL para venta rápida anónima).';
COMMENT ON COLUMN ventas.total IS 'Importe final cobrado al cliente (subtotal + igv - descuento).';
CREATE INDEX IF NOT EXISTS idx_ventas_fecha_estado ON ventas (fecha_venta DESC, estado);
CREATE INDEX IF NOT EXISTS idx_ventas_turno_caja_id ON ventas (turno_caja_id);
CREATE INDEX IF NOT EXISTS idx_ventas_usuario_id ON ventas (usuario_id);
CREATE INDEX IF NOT EXISTS idx_ventas_cliente_id ON ventas (cliente_id) WHERE cliente_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_ventas_metodo_pago ON ventas (metodo_pago);

CREATE TABLE IF NOT EXISTS detalle_ventas (
    id               BIGSERIAL PRIMARY KEY,
    venta_id         BIGINT        NOT NULL,
    producto_id      BIGINT        NOT NULL,
    cantidad         INTEGER       NOT NULL,
    precio_unitario  NUMERIC(12,2) NOT NULL,
    descuento_linea  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    subtotal_linea   NUMERIC(12,2) NOT NULL,
    igv_linea        NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total_linea      NUMERIC(12,2) NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_detalle_ventas_venta FOREIGN KEY (venta_id) REFERENCES ventas(id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_detalle_ventas_producto FOREIGN KEY (producto_id) REFERENCES productos(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT uq_detalle_ventas_venta_producto UNIQUE (venta_id, producto_id),
    CONSTRAINT chk_detalle_ventas_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_detalle_ventas_montos CHECK (
        precio_unitario >= 0 AND descuento_linea >= 0 AND subtotal_linea >= 0 AND igv_linea >= 0 AND total_linea >= 0
    ),
    CONSTRAINT chk_detalle_ventas_total_consistente CHECK (total_linea = ROUND(subtotal_linea + igv_linea - descuento_linea, 2))
);
COMMENT ON TABLE detalle_ventas IS 'Ítems vendidos dentro de cada comprobante de venta, con su IGV por línea.';
COMMENT ON COLUMN detalle_ventas.precio_unitario IS 'Precio unitario de venta al público (PVP) aplicado en el momento de la transacción.';
CREATE INDEX IF NOT EXISTS idx_detalle_ventas_producto_id ON detalle_ventas (producto_id);

-- ---------------------------------------------------------------- Kardex
CREATE TABLE IF NOT EXISTS movimientos_inventario (
    id               BIGSERIAL PRIMARY KEY,
    producto_id      BIGINT      NOT NULL,
    usuario_id       BIGINT      NOT NULL,
    compra_id        BIGINT,
    venta_id         BIGINT,
    tipo_movimiento  VARCHAR(30) NOT NULL,
    cantidad         INTEGER     NOT NULL,
    stock_anterior   INTEGER     NOT NULL,
    stock_nuevo      INTEGER     NOT NULL,
    motivo           TEXT        NOT NULL,
    fecha_movimiento TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_movimientos_producto FOREIGN KEY (producto_id) REFERENCES productos(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_movimientos_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_movimientos_compra FOREIGN KEY (compra_id) REFERENCES compras(id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_movimientos_venta FOREIGN KEY (venta_id) REFERENCES ventas(id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_movimientos_tipo CHECK (tipo_movimiento IN (
        'ENTRADA_COMPRA','SALIDA_VENTA','AJUSTE_POSITIVO','AJUSTE_NEGATIVO','DEVOLUCION_CLIENTE','DEVOLUCION_PROVEEDOR','MERMA'
    )),
    CONSTRAINT chk_movimientos_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_movimientos_stocks_no_negativos CHECK (stock_anterior >= 0 AND stock_nuevo >= 0),
    CONSTRAINT chk_movimientos_origen_exclusivo CHECK (NOT (compra_id IS NOT NULL AND venta_id IS NOT NULL)),
    CONSTRAINT chk_movimientos_calculo_stock CHECK (
        (tipo_movimiento IN ('ENTRADA_COMPRA','AJUSTE_POSITIVO','DEVOLUCION_CLIENTE') AND stock_nuevo = stock_anterior + cantidad)
        OR (tipo_movimiento IN ('SALIDA_VENTA','AJUSTE_NEGATIVO','DEVOLUCION_PROVEEDOR','MERMA') AND stock_nuevo = stock_anterior - cantidad)
    )
);
COMMENT ON TABLE movimientos_inventario IS 'Kardex histórico de todas las entradas, salidas, mermas y ajustes de inventario.';
CREATE INDEX IF NOT EXISTS idx_movimientos_producto_fecha ON movimientos_inventario (producto_id, fecha_movimiento DESC);
CREATE INDEX IF NOT EXISTS idx_movimientos_tipo_fecha ON movimientos_inventario (tipo_movimiento, fecha_movimiento DESC);
CREATE INDEX IF NOT EXISTS idx_movimientos_usuario_id ON movimientos_inventario (usuario_id);
CREATE INDEX IF NOT EXISTS idx_movimientos_compra_id ON movimientos_inventario (compra_id) WHERE compra_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_movimientos_venta_id ON movimientos_inventario (venta_id) WHERE venta_id IS NOT NULL;

-- ---------------------------------------------------------------- Triggers updated_at (trg_<tabla>_updated_at)
DO $$
DECLARE t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY['roles','usuarios','categorias','productos','proveedores','compras','detalle_compras',
        'clientes','cajas','turnos_caja','ventas','detalle_ventas','movimientos_inventario']
    LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_%s_updated_at ON %I', t, t);
        EXECUTE format('CREATE TRIGGER trg_%s_updated_at BEFORE UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION fn_actualizar_updated_at()', t, t);
    END LOOP;
END $$;
