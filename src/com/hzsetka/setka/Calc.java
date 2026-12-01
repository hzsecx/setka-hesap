package com.hzsetka.setka;

/** Pure calculation logic: rebar mesh weight and chain-link fence pricing. */
final class Calc {
    /** Standard welded mesh panel in Turkey/Azerbaijan: 2.15 x 5.00 m. */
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

    /**
     * Chain-link (rabitsa) weight, trade formula:
     * kg per m2 = 13.4 x wire(mm)^2 / cell(mm);
     * roll weight = kg/m2 x roll height x roll length.
     */
    /** Galvanized wire constant: kg/m2 = 13.4 * d^2 / cell_mm. */
    static final double GALV_CONST = 13.4;

    static final class Ceper {
        double kgPerM2;
        double rollArea;
        double rollKg;
        double rollPrice;
        int rolls;
        double totalArea;
        double totalKg;
        double wireCost;
        double labor;
        double extra;
        double finalCost;
    }

    static Ceper ceper(double cellWcm, double cellHcm, double wireMm, double rollHeightM,
                       double rollLengthM, double wirePricePerKg, double laborPerM2,
                       double laborTotal, double extra, int rollCount, double knownRollKg) {
        Ceper r = new Ceper();
        double cellW = Math.max(0, cellWcm);
        double cellH = Math.max(0, cellHcm);
        double rollH = Math.max(0, rollHeightM);
        double rollL = Math.max(0, rollLengthM);
        int rolls = Math.max(0, rollCount);

        double cellXmm = Math.max(0.1, cellW * 10.0);
        double cellYmm = Math.max(0.1, cellH * 10.0);
        double d = Math.max(0, wireMm);
        r.kgPerM2 = GALV_CONST * d * d / 2.0 * (1.0 / cellXmm + 1.0 / cellYmm);
        r.rollArea = rollH * rollL;
        r.rollKg = knownRollKg > 0 ? knownRollKg : r.kgPerM2 * r.rollArea;
        if (knownRollKg > 0 && r.rollArea > 0) {
            r.kgPerM2 = knownRollKg / r.rollArea;
        }
        r.rollPrice = r.rollKg * Math.max(0, wirePricePerKg);

        r.rolls = rolls;
        r.totalArea = rolls * r.rollArea;
        r.totalKg = rolls * r.rollKg;
        r.wireCost = r.rollPrice * r.rolls;
        r.labor = Math.max(0, laborTotal) + r.totalArea * Math.max(0, laborPerM2);
        r.extra = Math.max(0, extra);
        r.finalCost = r.wireCost + r.labor + r.extra;
        return r;
    }
}
