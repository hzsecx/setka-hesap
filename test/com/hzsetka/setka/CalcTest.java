package com.hzsetka.setka;

/** Plain-Java checks for the pricing formulas. Run with ./test.sh */
public class CalcTest {
    private static int failed = 0;

    private static void near(String name, double got, double want) {
        if (Math.abs(got - want) > 0.001) {
            failed++;
            System.out.printf("FAIL %s: got %.4f want %.4f%n", name, got, want);
        } else {
            System.out.printf("ok   %s = %.4f%n", name, got);
        }
    }

    public static void main(String[] args) {
        // Beton: 4 x 3 m + 12 x 0.75 m = 21 m, d=2.5 -> 0.8098 kg, 1.65/kg + 0.15
        Calc.Beton b = Calc.beton(4, 12, 3, 0.75, 2.5, 1.65, 0.15);
        near("beton.totalM", b.totalM, 21.0);
        near("beton.kg", b.kg, 0.8098);
        near("beton.wireCost", b.wireCost, 1.336);
        near("beton.final", b.finalCost, 1.486);

        // Ceper: 5 sm goz, 2.5 mm, 1.5 x 10 m top, 2.5/kg -> 1.675 kg/m2, 25.125 kg
        Calc.Ceper c = Calc.ceper(5, 5, 2.5, 1.5, 10, 2.5, 0, 9, 0, 1, 0);
        near("ceper.kgPerM2", c.kgPerM2, 1.675);
        near("ceper.rollKg", c.rollKg, 25.125);
        near("ceper.rollPrice", c.rollPrice, 62.8125);
        near("ceper.final", c.finalCost, 71.8125);

        // Ceper with supplier weight 9.6 kg -> 24.00
        Calc.Ceper k = Calc.ceper(5, 5, 2.5, 1.5, 10, 2.5, 0, 0, 0, 1, 9.6);
        near("ceper.knownWeight.price", k.rollPrice, 24.0);

        // 2.5 sm goz, 2.5 mm -> 3.35 kg/m2
        Calc.Ceper s = Calc.ceper(2.5, 2.5, 2.5, 1.5, 10, 2.5, 0, 0, 0, 1, 0);
        near("ceper.2.5sm.kgPerM2", s.kgPerM2, 3.35);

        System.out.println(failed == 0 ? "ALL TESTS PASSED" : failed + " TEST(S) FAILED");
        if (failed != 0) System.exit(1);
    }
}
