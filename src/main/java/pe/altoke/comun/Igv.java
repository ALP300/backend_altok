package pe.altoke.comun;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Importes de una línea. En ventas el precio ya incluye IGV; en compras el costo no lo incluye. */
public record Igv(BigDecimal subtotal, BigDecimal igv, BigDecimal total) {
    public static final BigDecimal TASA = new BigDecimal("0.18");
    public static final Igv CERO = new Igv(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    public static Igv incluido(BigDecimal precio, int cantidad, boolean afecto) {
        BigDecimal total = dinero(precio.multiply(BigDecimal.valueOf(cantidad)));
        BigDecimal base = afecto ? total.divide(BigDecimal.ONE.add(TASA), 2, RoundingMode.HALF_UP) : total;
        return new Igv(base, total.subtract(base), total);
    }

    public static Igv adicional(BigDecimal costo, int cantidad, boolean afecto) {
        BigDecimal base = dinero(costo.multiply(BigDecimal.valueOf(cantidad)));
        BigDecimal igv = afecto ? dinero(base.multiply(TASA)) : dinero(BigDecimal.ZERO);
        return new Igv(base, igv, base.add(igv));
    }

    public Igv mas(Igv otro) {
        return new Igv(subtotal.add(otro.subtotal), igv.add(otro.igv), total.add(otro.total));
    }

    private static BigDecimal dinero(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
