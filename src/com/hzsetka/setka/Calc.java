package com.hzsetka.setka;

/** Pure calculation logic: mesh weight and fence quantities. */
final class Calc {
    /** Standard welded mesh panel in Turkey: 2.15 x 5.00 m. */
    static final double PANEL_M2 = 2.15 * 5.00;
    /** Steel density, kg per mm3. */
    private static final double STEEL_KG_PER_MM3 = 7.85e-6;

    private Calc() {}

    /** kg per m2 for one layer of mesh with given cell size and wire diameter. */
    static double kgPerM2(int spacingCm, int wireMm) {
        if (spacingCm <= 0 || wireMm <= 0) return 0;
        double wireAreaMm2 = Math.PI * wireMm * wireMm / 4.0;
        double kgPerMeter = wireAreaMm2 * 1000.0 * STEEL_KG_PER_MM3;
        return 2.0 * (100.0 / spacingCm) * kgPerMeter;
    }

    static final class Beton {
        double area;
        double kgPerM2;
        double kg;
        double kgWaste;
        double cost;
        int panels;
    }

    static Beton beton(double widthM, double lengthM, int layers, int spacingCm, int wireMm,
                       double wastePct, double pricePerKg) {
        Beton r = new Beton();
        double area = Math.max(0, widthM) * Math.max(0, lengthM);
        int lay = Math.max(1, Math.min(4, layers));
        double waste = Math.max(0, Math.min(50, wastePct));

        r.area = area;
        r.kgPerM2 = kgPerM2(spacingCm, wireMm) * lay;
        r.kg = area * r.kgPerM2;
        r.kgWaste = r.kg * (1.0 + waste / 100.0);
        r.panels = (int) Math.ceil((area * (1.0 + waste / 100.0)) / PANEL_M2) * lay;
        r.cost = r.kgWaste * Math.max(0, pricePerKg);
        return r;
    }

    static final class Ceper {
        int panels;
        int posts;
        double wireM2;
        double braceM;
        double cost;
    }

    static Ceper ceper(double perimeterM, double heightM, double panelWidthM, int braceRows,
                       int gates, double gateWidthM, double panelPrice, double postPrice) {
        Ceper r = new Ceper();
        double perimeter = Math.max(0, perimeterM);
        double gateTotal = Math.max(0, gates) * Math.max(0, gateWidthM);
        double covered = Math.max(0, perimeter - gateTotal);

        r.panels = panelWidthM > 0 ? (int) Math.ceil(covered / panelWidthM) : 0;
        r.posts = r.panels + 1 + Math.max(0, gates) * 2;
        r.wireM2 = perimeter * Math.max(0, heightM);
        r.braceM = perimeter * Math.max(0, braceRows);
        r.cost = r.panels * Math.max(0, panelPrice) + r.posts * Math.max(0, postPrice);
        return r;
    }
}
