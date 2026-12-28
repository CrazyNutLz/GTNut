package io.github.crazynutlz.gtnut;

/** One server thread. No game references, per-call objects, locks or shared RNG. */
public final class Meter {
    public static final int POWER = 0, DEMAND = 1, SLOTS = 2, RECIPES = 3, ORDER = 4, ALL = 5;
    static final String[] NAMES = {"power", "demand", "slots", "recipes", "order", "all"};
    // First draw selects whole transfers and slot queries. Timer draws use
    // another stream. All consumers of a selected transfer stay together.
    private static final int[] MASK = {31, 255, 31, 7, 31};
    static final int LIMIT = 64;
    public static final Meter ORIGINAL = new Meter();
    static volatile Window active;

    long calls, hits, work, timed, nanos, capped;
    long pairs, originalNs, normalNs, wins;
    double sumSquaresMs;
    private int remaining, random, draw;

    /** Null on ordinary ticks, disabled modules, and every other thread. */
    public static Window capture() {
        Window window = active;
        return window != null && window.owner == Thread.currentThread() ? window : null;
    }

    public static Meter current(int feature) {
        Window window = capture();
        return window == null ? null : window.get(feature);
    }

    public boolean admit(int feature) {
        int x = draw;
        x ^= x << 13;
        x ^= x >>> 17;
        draw = x ^ (x << 5);
        return (draw & (feature == POWER ? 15 : 3)) == 0;
    }

    public boolean answer(long timer, boolean value) {
        if (timer != 0) finish(timer);
        return value;
    }

    public void attempt() { ++calls; }
    public void saved(int units) { work += units; }

    public long hit(int feature) {
        ++hits;
        if (feature == DEMAND || feature == SLOTS) ++work;
        if (remaining == 0) {
            ++capped;
            return 0;
        }
        int x = random;
        x ^= x << 13;
        x ^= x >>> 17;
        random = x ^ (x << 5);
        if ((random & MASK[feature]) != 0) return 0;
        --remaining;
        return System.nanoTime();
    }

    public void finish(long start) {
        nanos += System.nanoTime() - start;
        ++timed;
    }

    void pair(long original, long normal) {
        ++pairs;
        originalNs += original;
        normalNs += normal;
        if (original > normal) ++wins;
        double diff = (original - normal) / 1e6;
        sumSquaresMs += diff * diff;
    }

    public static final class Window {
        Thread owner = Thread.currentThread();
        final Meter[] rows = new Meter[NAMES.length];
        final int mask;
        int control = -1, samples, ticks;

        Window(int enabled) {
            mask = enabled;
            for (int i = 0; i < rows.length; i++) rows[i] = new Meter();
        }

        public Meter get(int feature) {
            if (control >= 0) return control == feature || control == ALL ? ORIGINAL : null;
            return (mask & 1 << feature) != 0 ? rows[feature] : null;
        }

        void observe(int seed) {
            ++samples;
            control = -1;
            for (int i = 0; i < ALL; ++i) {
                rows[i].remaining = LIMIT;
                rows[i].draw = (Integer.rotateLeft(seed, 11) ^ (0x7f4a7c15 * (i + 1))) | 1;
                rows[i].random = (seed + i * 0x9e3779b9) | 1;
            }
            active = this;
        }

        void baseline(int feature) {
            control = feature;
            active = this;
        }
    }
}
