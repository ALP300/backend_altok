-- Datos semilla de db_altoke (idempotentes). Origen: script db_altoke.sql, sección 10.

INSERT INTO roles (codigo, nombre, descripcion) VALUES
    ('ADMIN',      'Administrador',        'Acceso total a configuración, reportes, usuarios y operaciones.'),
    ('SUPERVISOR', 'Supervisor de Tienda', 'Supervisión de caja, anulaciones, compras y ajustes de inventario.'),
    ('CAJERO',     'Cajero POS',           'Apertura/cierre de turno y registro de ventas en punto de venta.'),
    ('ALMACENERO', 'Encargado de Almacén', 'Recepción de compras, conteo de stock y registro de mermas.')
ON CONFLICT (codigo) DO NOTHING;

-- Estos hashes son de ejemplo: no corresponden a ninguna contraseña. El backend los reemplaza
-- al arrancar si se define ALTOKE_PASSWORD_INICIAL (ver PasswordInicial.java).
INSERT INTO usuarios (rol_id, username, email, password_hash, nombre_completo, dni, telefono, ultimo_acceso_at)
SELECT r.id, v.username, v.email, v.password_hash, v.nombre, v.dni, v.telefono, NOW() - v.hace::INTERVAL
FROM (VALUES
    ('ADMIN', 'admin.altoke', 'admin@altoke.pe', '$2b$12$LQv3c1yqBWVHxkd0LHAkCOYz6TtxMQJqhN8/X4.V1nJ3oV2fK5fKe', 'Ronaldo Paredes Quispe', '71234567', '987654321', '1 hour'),
    ('SUPERVISOR', 'sup.lucia', 'lucia.torres@altoke.pe', '$2b$12$8K1p/a0dL1LXMIgoEDFrwOfMQJqhN8/X4.V1nJ3oV2fK5fKe99812', 'Lucía Torres Vargas', '72345678', '987111222', '3 hours'),
    ('CAJERO', 'cajero1', 'mateo.silva@altoke.pe', '$2b$12$9X2q/b1eM2MYNJhpFEGsxPgNRKriO9/Y5.W2oK4pW3gL6gLf00923', 'Mateo Silva Huamán', '73456789', '986333444', '4 hours'),
    ('ALMACENERO', 'almacen1', 'diego.rojas@altoke.pe', '$2b$12$7J0o/z9cK0KWLHfnDCEqvNeLPJpgM7/W3.U0mI2nU1eJ4eJd88701', 'Diego Rojas Mendoza', '74567890', '985555666', '6 hours')
) AS v(rol, username, email, password_hash, nombre, dni, telefono, hace)
JOIN roles r ON r.codigo = v.rol
ON CONFLICT (username) DO NOTHING;

INSERT INTO categorias (nombre, descripcion) VALUES
    ('Bebidas Frías',               'Gaseosas, aguas, rehidratantes y jugos refrigerados.'),
    ('Snacks y Confitería',         'Papas fritas, galletas, chocolates y piqueos.'),
    ('Lácteos y Panadería',         'Leches, yogures, panes de molde y embolsados.'),
    ('Abarrotes',                   'Productos básicos de despensa y consumo diario.'),
    ('Cuidado Personal y Limpieza', 'Detergentes, papel higiénico y artículos de aseo.'),
    ('Bebidas Alcohólicas',         'Cervezas y bebidas listas para tomar (venta +18).')
ON CONFLICT (nombre) DO NOTHING;

INSERT INTO productos (categoria_id, codigo_barras, sku, nombre, marca, unidad_medida, precio_compra, precio_venta, stock_actual, stock_minimo)
SELECT c.id, v.codigo_barras, v.sku, v.nombre, v.marca, v.unidad, v.compra, v.venta, v.stock, v.minimo
FROM (VALUES
    ('Bebidas Frías', '7750182001011', 'BEB-001', 'Inca Kola Original 500 ml', 'Inca Kola', 'BOTELLA', 2.36, 3.50, 42, 15),
    ('Bebidas Frías', '7750182001028', 'BEB-002', 'Agua Mineral San Luis Sin Gas 625 ml', 'San Luis', 'BOTELLA', 1.18, 2.00, 42, 20),
    ('Bebidas Frías', '7750182001035', 'BEB-003', 'Powerade Mora Azul 500 ml', 'Powerade', 'BOTELLA', 2.95, 4.50, 8, 12),
    ('Snacks y Confitería', '7750243002014', 'SNK-001', 'Papas Lays Clásicas 160 g', 'Lays', 'BOLSA', 4.72, 6.50, 29, 10),
    ('Snacks y Confitería', '7750243002021', 'SNK-002', 'Doritos Queso Atrevido 150 g', 'Doritos', 'BOLSA', 5.31, 7.00, 19, 10),
    ('Snacks y Confitería', '7750670003019', 'SNK-003', 'Galleta Casino Menta Paquete x6', 'Victoria', 'PAQUETE', 1.18, 2.00, 5, 15),
    ('Lácteos y Panadería', '7750885004012', 'LAC-001', 'Leche Evaporada Gloria Entera 400 g', 'Gloria', 'LATA', 3.60, 4.80, 30, 12),
    ('Lácteos y Panadería', '7750106004025', 'LAC-002', 'Pan de Molde Blanco Bimbo 480 g', 'Bimbo', 'PAQUETE', 6.20, 8.50, 4, 8),
    ('Abarrotes', '7751271005018', 'ABA-001', 'Arroz Extra Costeño 750 g', 'Costeño', 'BOLSA', 3.80, 5.00, 25, 10),
    ('Cuidado Personal y Limpieza', '7750102006014', 'LIM-001', 'Detergente Bolívar Floral 450 g', 'Bolívar', 'BOLSA', 5.90, 8.00, 14, 6),
    ('Cuidado Personal y Limpieza', '7750102006021', 'LIM-002', 'Papel Higiénico Suave Cuidado x4 rollos', 'Suave', 'PAQUETE', 4.50, 6.50, 3, 10),
    ('Bebidas Alcohólicas', '7750241007016', 'LIC-001', 'Cerveza Pilsen Callao Lata 355 ml', 'Pilsen Callao', 'LATA', 3.54, 5.50, 36, 12)
) AS v(categoria, codigo_barras, sku, nombre, marca, unidad, compra, venta, stock, minimo)
JOIN categorias c ON c.nombre = v.categoria
ORDER BY v.codigo_barras
ON CONFLICT (codigo_barras) DO NOTHING;

INSERT INTO proveedores (ruc, razon_social, nombre_comercial, contacto_nombre, telefono, email, direccion) VALUES
    ('20101024645', 'Corporación Lindley S.A.', 'Arca Continental Lindley', 'Andrea Castillo', '01-3194000', 'pedidos@lindley.pe', 'Av. Javier Prado Este 6210, La Molina, Lima'),
    ('20504218832', 'PepsiCo Alimentos Perú S.R.L.', 'Frito Lay Perú', 'Jorge Benítez', '01-4118000', 'ventas.peru@pepsico.com', 'Av. El Derby 250, Santiago de Surco, Lima'),
    ('20100055237', 'Alicorp S.A.A.', 'Alicorp Distribución', 'Valeria Gómez', '01-3150800', 'atencion.bodegas@alicorp.com.pe', 'Av. Argentina 4793, Carmen de la Legua, Callao')
ON CONFLICT (ruc) DO NOTHING;

INSERT INTO compras (proveedor_id, usuario_id, tipo_comprobante, serie, numero_comprobante, fecha_compra, subtotal, igv, total, estado, observaciones)
SELECT p.id, u.id, 'FACTURA', v.serie, v.numero, NOW() - v.hace::INTERVAL, v.subtotal, v.igv, v.total, v.estado, v.obs
FROM (VALUES
    ('20101024645', 'almacen1',  'F001', '00012450', '2 days',   204.00, 36.72, 240.72, 'RECIBIDA',  'Reposición semanal de bebidas frías.'),
    ('20504218832', 'almacen1',  'F002', '00008912', '27 hours', 210.00, 37.80, 247.80, 'RECIBIDA',  'Reposición de snacks embolsados.'),
    ('20100055237', 'sup.lucia', 'F005', '00045120', '2 hours',  115.00, 20.70, 135.70, 'PENDIENTE', 'Orden pendiente de entrega en puerta de almacén.')
) AS v(ruc, username, serie, numero, hace, subtotal, igv, total, estado, obs)
JOIN proveedores p ON p.ruc = v.ruc
JOIN usuarios u ON u.username = v.username
ON CONFLICT (proveedor_id, tipo_comprobante, serie, numero_comprobante) DO NOTHING;

INSERT INTO detalle_compras (compra_id, producto_id, cantidad, costo_unitario, subtotal_linea, igv_linea, total_linea, fecha_vencimiento)
SELECT c.id, p.id, v.cantidad, v.costo, v.subtotal, v.igv, v.total, CURRENT_DATE + v.dias
FROM (VALUES
    ('20101024645', 'F001', '00012450', '7750182001011', 48, 2.00,  96.00, 17.28, 113.28, 180),
    ('20101024645', 'F001', '00012450', '7750182001028', 48, 1.00,  48.00,  8.64,  56.64, 365),
    ('20101024645', 'F001', '00012450', '7750182001035', 24, 2.50,  60.00, 10.80,  70.80, 150),
    ('20504218832', 'F002', '00008912', '7750243002014', 30, 4.00, 120.00, 21.60, 141.60, 120),
    ('20504218832', 'F002', '00008912', '7750243002021', 20, 4.50,  90.00, 16.20, 106.20, 120),
    ('20100055237', 'F005', '00045120', '7750670003019', 40, 1.00,  40.00,  7.20,  47.20, 210),
    ('20100055237', 'F005', '00045120', '7750102006014', 15, 5.00,  75.00, 13.50,  88.50, NULL)
) AS v(ruc, serie, numero, codigo_barras, cantidad, costo, subtotal, igv, total, dias)
JOIN productos p ON p.codigo_barras = v.codigo_barras
JOIN proveedores pr ON pr.ruc = v.ruc
JOIN compras c ON c.proveedor_id = pr.id AND c.serie = v.serie AND c.numero_comprobante = v.numero
ON CONFLICT (compra_id, producto_id) DO NOTHING;

INSERT INTO clientes (tipo_cliente, tipo_documento, numero_documento, nombre_completo)
SELECT 'OCASIONAL', 'SIN_DOC', NULL, 'Cliente Ocasional - Público General'
WHERE NOT EXISTS (SELECT 1 FROM clientes WHERE tipo_cliente = 'OCASIONAL' AND tipo_documento = 'SIN_DOC');

INSERT INTO clientes (tipo_cliente, tipo_documento, numero_documento, nombre_completo, telefono, email, direccion, puntos_fidelidad) VALUES
    ('REGISTRADO', 'DNI', '45891234', 'María Fernanda Quispe Chávez', '991223344', 'mquispe@gmail.com', 'Jr. Los Jazmines 340, Lince', 145),
    ('REGISTRADO', 'DNI', '47112233', 'Carlos Alberto Mendoza Ríos', '994556677', 'cmendoza@outlook.com', 'Av. Arequipa 1820, Dpto. 402, Lince', 60),
    ('REGISTRADO', 'RUC', '20601234567', 'Bodega & Servicios El Sol S.A.C.', '01-4229090', 'facturacion@elsol.pe', 'Av. Petit Thouars 2410, Lince', 320)
ON CONFLICT (tipo_documento, numero_documento) WHERE numero_documento IS NOT NULL DO NOTHING;

INSERT INTO cajas (codigo, nombre, ubicacion) VALUES
    ('CAJA-01', 'Caja Principal 01', 'Ingreso principal - Mostrador derecho'),
    ('CAJA-02', 'Caja Express 02',   'Pasillo central - Atención rápida')
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO turnos_caja (codigo_turno, caja_id, usuario_id, fecha_apertura, fecha_cierre, monto_inicial, total_ventas_efectivo,
                         total_ventas_digital, monto_esperado_cierre, monto_real_cierre, diferencia, estado, observaciones)
SELECT 'TURNO-0001-CERRADO', c.id, u.id, NOW() - INTERVAL '1 day', NOW() - INTERVAL '16 hours',
       200.00, 13.50, 29.00, 213.50, 213.50, 0.00, 'CERRADO', 'Arqueo cuadrado sin novedades.'
FROM cajas c, usuarios u WHERE c.codigo = 'CAJA-01' AND u.username = 'cajero1'
ON CONFLICT (codigo_turno) DO NOTHING;

INSERT INTO turnos_caja (codigo_turno, caja_id, usuario_id, fecha_apertura, monto_inicial, total_ventas_efectivo,
                         total_ventas_digital, estado, observaciones)
SELECT 'TURNO-0002-ABIERTO', c.id, u.id, NOW() - INTERVAL '4 hours', 250.00, 0.00, 39.40, 'ABIERTO', 'Turno actual en operación.'
FROM cajas c, usuarios u WHERE c.codigo = 'CAJA-01' AND u.username = 'cajero1'
ON CONFLICT (codigo_turno) DO NOTHING;

INSERT INTO ventas (turno_caja_id, usuario_id, cliente_id, tipo_comprobante, serie, numero_correlativo, fecha_venta, metodo_pago,
                    referencia_pago, subtotal, igv, total, monto_recibido, vuelto, estado, observaciones)
SELECT t.id, u.id,
       CASE WHEN v.doc = 'SIN_DOC' THEN (SELECT MIN(id) FROM clientes WHERE tipo_cliente = 'OCASIONAL' AND tipo_documento = 'SIN_DOC')
            ELSE (SELECT id FROM clientes WHERE tipo_documento = v.doc AND numero_documento = v.numdoc) END,
       v.tipo, v.serie, v.numero, NOW() - v.hace::INTERVAL, v.metodo, v.referencia,
       v.subtotal, v.igv, v.total, v.recibido, v.vuelto, v.estado, v.obs
FROM (VALUES
    ('TURNO-0001-CERRADO', 'SIN_DOC', NULL,          'BOLETA',  'B001', '00000001', '20 hours',   'EFECTIVO', NULL,              11.44, 2.06, 13.50, 20.00, 6.50, 'COMPLETADA', 'Venta rápida en mostrador.'),
    ('TURNO-0001-CERRADO', 'DNI',     '45891234',    'BOLETA',  'B001', '00000002', '19 hours',   'YAPE',     'YAPE-8941203',    24.57, 4.43, 29.00, 29.00, 0.00, 'COMPLETADA', 'Pago verificado por QR Yape.'),
    ('TURNO-0002-ABIERTO', 'RUC',     '20601234567', 'FACTURA', 'F001', '00000001', '3 hours',    'TARJETA',  'POS-VISA-441092', 22.37, 4.03, 26.40, 26.40, 0.00, 'COMPLETADA', 'Factura electrónica enviada al correo del cliente.'),
    ('TURNO-0002-ABIERTO', NULL,      NULL,          'TICKET',  'T001', '00000001', '1 hour',     'PLIN',     'PLIN-551029',     11.02, 1.98, 13.00, 13.00, 0.00, 'COMPLETADA', 'Venta rápida sin registro de cliente.'),
    ('TURNO-0002-ABIERTO', 'DNI',     '47112233',    'BOLETA',  'B001', '00000003', '30 minutes', 'EFECTIVO', NULL,               6.78, 1.22,  8.00,  0.00, 0.00, 'ANULADA',    'Anulada por cambio de producto solicitado por el cliente.')
) AS v(turno, doc, numdoc, tipo, serie, numero, hace, metodo, referencia, subtotal, igv, total, recibido, vuelto, estado, obs)
JOIN turnos_caja t ON t.codigo_turno = v.turno
JOIN usuarios u ON u.username = 'cajero1'
ON CONFLICT (tipo_comprobante, serie, numero_correlativo) DO NOTHING;

INSERT INTO detalle_ventas (venta_id, producto_id, cantidad, precio_unitario, subtotal_linea, igv_linea, total_linea)
SELECT vt.id, p.id, d.cantidad, d.precio, d.subtotal, d.igv, d.total
FROM (VALUES
    ('BOLETA',  'B001', '00000001', '7750182001011', 2, 3.50,  5.93, 1.07,  7.00),
    ('BOLETA',  'B001', '00000001', '7750243002014', 1, 6.50,  5.51, 0.99,  6.50),
    ('BOLETA',  'B001', '00000002', '7750241007016', 4, 5.50, 18.64, 3.36, 22.00),
    ('BOLETA',  'B001', '00000002', '7750243002021', 1, 7.00,  5.93, 1.07,  7.00),
    ('FACTURA', 'F001', '00000001', '7750182001028', 6, 2.00, 10.17, 1.83, 12.00),
    ('FACTURA', 'F001', '00000001', '7750885004012', 3, 4.80, 12.20, 2.20, 14.40),
    ('TICKET',  'T001', '00000001', '7750182001035', 2, 4.50,  7.63, 1.37,  9.00),
    ('TICKET',  'T001', '00000001', '7750670003019', 2, 2.00,  3.39, 0.61,  4.00),
    ('BOLETA',  'B001', '00000003', '7750102006014', 1, 8.00,  6.78, 1.22,  8.00)
) AS d(tipo, serie, numero, codigo_barras, cantidad, precio, subtotal, igv, total)
JOIN productos p ON p.codigo_barras = d.codigo_barras
JOIN ventas vt ON vt.tipo_comprobante = d.tipo AND vt.serie = d.serie AND vt.numero_correlativo = d.numero
ON CONFLICT (venta_id, producto_id) DO NOTHING;

-- Kardex: entradas por compra
INSERT INTO movimientos_inventario (producto_id, usuario_id, compra_id, tipo_movimiento, cantidad, stock_anterior, stock_nuevo, motivo, fecha_movimiento)
SELECT d.producto_id, u.id, c.id, 'ENTRADA_COMPRA', d.cantidad, 0, d.cantidad,
       'Ingreso por compra ' || c.serie || '-' || c.numero_comprobante, c.fecha_compra
FROM compras c
JOIN proveedores pr ON pr.id = c.proveedor_id
JOIN detalle_compras d ON d.compra_id = c.id
JOIN usuarios u ON u.username = 'almacen1'
WHERE (pr.ruc, c.serie, c.numero_comprobante) IN (('20101024645', 'F001', '00012450'), ('20504218832', 'F002', '00008912'))
  AND NOT EXISTS (SELECT 1 FROM movimientos_inventario mi
                  WHERE mi.compra_id = c.id AND mi.producto_id = d.producto_id AND mi.tipo_movimiento = 'ENTRADA_COMPRA');

-- Kardex: inventario inicial de productos sin compra previa
INSERT INTO movimientos_inventario (producto_id, usuario_id, tipo_movimiento, cantidad, stock_anterior, stock_nuevo, motivo, fecha_movimiento)
SELECT p.id, u.id, 'AJUSTE_POSITIVO', m.cantidad, 0, m.cantidad, m.motivo, NOW() - INTERVAL '3 days'
FROM (VALUES
    ('7750241007016', 40, 'SEED-INI-LIC001: Inventario inicial de apertura Cerveza Pilsen.'),
    ('7750885004012', 33, 'SEED-INI-LAC001: Inventario inicial de apertura Leche Gloria.'),
    ('7750670003019',  7, 'SEED-INI-SNK003: Inventario inicial de apertura Galleta Casino.')
) AS m(codigo_barras, cantidad, motivo)
JOIN productos p ON p.codigo_barras = m.codigo_barras
JOIN usuarios u ON u.username = 'almacen1'
WHERE NOT EXISTS (SELECT 1 FROM movimientos_inventario mi WHERE mi.producto_id = p.id AND mi.motivo = m.motivo);

-- Kardex: salidas por ventas completadas
INSERT INTO movimientos_inventario (producto_id, usuario_id, venta_id, tipo_movimiento, cantidad, stock_anterior, stock_nuevo, motivo, fecha_movimiento)
SELECT p.id, u.id, vt.id, 'SALIDA_VENTA', m.cantidad, m.anterior, m.anterior - m.cantidad,
       'Salida por venta ' || m.serie || '-' || m.numero, vt.fecha_venta
FROM (VALUES
    ('BOLETA',  'B001', '00000001', '7750182001011', 2, 48),
    ('BOLETA',  'B001', '00000001', '7750243002014', 1, 30),
    ('BOLETA',  'B001', '00000002', '7750241007016', 4, 40),
    ('BOLETA',  'B001', '00000002', '7750243002021', 1, 20),
    ('FACTURA', 'F001', '00000001', '7750182001028', 6, 48),
    ('FACTURA', 'F001', '00000001', '7750885004012', 3, 33),
    ('TICKET',  'T001', '00000001', '7750182001035', 2, 24),
    ('TICKET',  'T001', '00000001', '7750670003019', 2,  7)
) AS m(tipo, serie, numero, codigo_barras, cantidad, anterior)
JOIN productos p ON p.codigo_barras = m.codigo_barras
JOIN ventas vt ON vt.tipo_comprobante = m.tipo AND vt.serie = m.serie AND vt.numero_correlativo = m.numero
JOIN usuarios u ON u.username = 'cajero1'
WHERE NOT EXISTS (SELECT 1 FROM movimientos_inventario mi
                  WHERE mi.venta_id = vt.id AND mi.producto_id = p.id AND mi.tipo_movimiento = 'SALIDA_VENTA');

-- Kardex: merma y devolución a proveedor de ejemplo
INSERT INTO movimientos_inventario (producto_id, usuario_id, tipo_movimiento, cantidad, stock_anterior, stock_nuevo, motivo, fecha_movimiento)
SELECT p.id, u.id, m.tipo, m.cantidad, m.anterior, m.anterior - m.cantidad, m.motivo, NOW() - m.hace::INTERVAL
FROM (VALUES
    ('7750182001011', 'sup.lucia', 'MERMA', 4, 46, '12 hours', 'SEED-MERMA-01: Envases dañados durante acomodo en exhibidora refrigerada.'),
    ('7750182001035', 'almacen1', 'DEVOLUCION_PROVEEDOR', 14, 22, '45 minutes', 'SEED-DEV-01: Devolución al proveedor Lindley por tapas defectuosas en lote.')
) AS m(codigo_barras, username, tipo, cantidad, anterior, hace, motivo)
JOIN productos p ON p.codigo_barras = m.codigo_barras
JOIN usuarios u ON u.username = m.username
WHERE NOT EXISTS (SELECT 1 FROM movimientos_inventario mi
                  WHERE mi.producto_id = p.id AND mi.motivo LIKE SPLIT_PART(m.motivo, ':', 1) || ':%');
