package me.rexsystems.rexJobs.job;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormulaTest {

    @Test
    void precedenceAndPower() {
        Formula f = Formula.compile("2 + 3 * 4 ^ 2", "level");
        assertEquals(50, f.eval(0), 1e-9);
        assertEquals(512, Formula.compile("2 ^ 3 ^ 2", "x").eval(0), 1e-9);
        assertEquals(-4, Formula.compile("-2 ^ 2", "x").eval(0), 1e-9);
        assertEquals(20, Formula.compile("(2 + 3) * 4", "x").eval(0), 1e-9);
    }

    @Test
    void variablesAreCaseInsensitiveAndOrdered() {
        Formula f = Formula.compile("base * (1 + (LEVEL - 1) * 0.02)", "base", "level", "prestige");
        assertEquals(1.98, f.eval(1, 50, 0), 1e-9);
        assertEquals(10, f.eval(10, 1, 0), 1e-9);
    }

    @Test
    void functions() {
        Formula f = Formula.compile("max(1, min(level, 5)) + floor(2.7) + sqrt(16) + abs(-1) + round(1.5)", "level");
        assertEquals(5 + 2 + 4 + 1 + 2, f.eval(9), 1e-9);
        assertEquals(2, Formula.compile("log(100)", "x").eval(0), 1e-9);
    }

    @Test
    void divisionByZeroIsZero() {
        assertEquals(0, Formula.compile("5 / level", "level").eval(0), 1e-9);
    }

    @Test
    void readableErrors() {
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
                () -> Formula.compile("lvl * 2", "level"));
        assertTrue(unknown.getMessage().contains("lvl"));
        assertThrows(IllegalArgumentException.class, () -> Formula.compile("(1 + 2", "x"));
        assertThrows(IllegalArgumentException.class, () -> Formula.compile("1 + ", "x"));
        assertThrows(IllegalArgumentException.class, () -> Formula.compile("1 2", "x"));
        assertThrows(IllegalArgumentException.class, () -> Formula.compile("foo(1)", "x"));
        assertThrows(IllegalArgumentException.class, () -> Formula.compile("", "x"));
    }

    @Test
    void defaultCurveGrows() {
        Formula curve = Formula.compile("100 * level ^ 1.4 + 50", "level", "prestige");
        double previous = 0;
        for (int level = 1; level <= 100; level++) {
            double needed = curve.eval(level, 0);
            assertTrue(needed > previous);
            previous = needed;
        }
        assertEquals(150, curve.eval(1, 0), 1e-9);
    }
}
