package com.hzsetka.setka;

/** Pure calculation logic: rebar mesh weight and chain-link fence pricing. */
final class Calc {
    private Calc() {}

    /** Rebar weight per meter: kg/m = 0.00617 x d^2 (d in mm). */
    static final double REBAR_KG_PER_M_MM2 = 0.00617;

    static final class Beton {
        double longM;
        double shortM;
        double totalM;
        double area;
        double kgPerM2;
        double kg;
        double wireCost;
        double labor;
        double finalCost;
    }

    static Beton beton(int longCount, int shortCount, double lengthM, double widthM,
                       double wireMm, double pricePerKg, double laborTotal) {
        Beton r = new Beton();
        double len = Math.max(0, lengthM);
        double wid = Math.max(0, widthM);
        double d = Math.max(0, wireMm);

        r.longM = Math.max(0, longCount) * len;
        r.shortM = Math.max(0, shortCount) * wid;
        r.totalM = r.longM + r.shortM;
        r.area = len * wid;
        r.kg = r.totalM * REBAR_KG_PER_M_MM2 * d * d;
        r.kgPerM2 = r.area > 0 ? r.kg / r.area : 0;
        r.wireCost = r.kg * Math.max(0, pricePerKg);
        r.labor = Math.max(0, laborTotal);
        r.finalCost = r.wireCost + r.labor;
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
