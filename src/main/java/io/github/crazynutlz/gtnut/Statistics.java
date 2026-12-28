package io.github.crazynutlz.gtnut;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Properties;

/** Tick boundaries are supplied by FML. Separate passive and optional paired ticks. */
final class Statistics {
    static int enabled;
    static boolean detail, compare;

    static List<String> configure(List<String> mixins, Properties settings) {
        enabled = 0;
        detail = compare = false;
        if (!Compatibility.enabled(settings, "stats")) return mixins;
        String[] keys = {"CableMixin", "DemandMixin", "MachineSlotsMixin", "RecipeQueryMixin", "IngredientMixin"};
        for (int i = 0; i < keys.length; ++i) if (mixins.contains(keys[i])) enabled |= 1 << i;
        compare = enabled != 0 && "true".equals(settings.getProperty("gtnut.compare"));
        detail = compare || (enabled != 0 && "true".equals(settings.getProperty("gtnut.detail")));
        if (!detail) return mixins;
        List<String> result = new ArrayList<>();
        for (String name : mixins) result.add(name.equals("RecipeBackendMixin") ? name : "Trace" + name);
        return result;
    }

    private final Random random;
    private final int mask;
    private final boolean paired;
    private final StatsLog log;
    private Meter.Window window;
    private long start, first, ticks;
    private boolean inside, originalFirst;
    private int feature = -1;
    private boolean second;

    Statistics(int mask, boolean paired, StatsLog log, long seed) {
        this.mask = mask;
        this.paired = paired;
        this.log = log;
        this.random = new Random(seed);
        window = new Meter.Window(mask);
    }

    void begin() {
        if (Thread.currentThread() != window.owner) return;
        if (inside) Meter.active = null;
        if (log.failed) {
            inside = false;
            feature = -1;
            return;
        }
        if (inside) feature = -1; // Missing END. Never use an incomplete pair.
        inside = true;
        second = feature >= 0;
        if (!second && paired && ticks >= 1200 && window.ticks < 1199 && random.nextInt(64) == 0) {
            do {
                feature = random.nextInt(Meter.ALL + 1);
            } while (feature != Meter.ALL && (mask & 1 << feature) == 0);
            originalFirst = random.nextBoolean();
        }
        if (feature >= 0) {
            if (second != originalFirst) window.baseline(feature);
            start = System.nanoTime();
        } else if (random.nextInt(64) == 0) {
            window.observe(random.nextInt());
        }
    }

    void end() {
        if (!inside || Thread.currentThread() != window.owner) return;
        if (Meter.active != null) Meter.active = null;
        inside = false;
        if (feature >= 0) {
            long elapsed = System.nanoTime() - start;
            if (second) {
                window.rows[feature].pair(originalFirst ? first : elapsed, originalFirst ? elapsed : first);
                feature = -1;
            } else first = elapsed;
        }
        ++ticks;
        if (++window.ticks == 1200) flush();
    }

    private void flush() {
        Meter.Window finished = window;
        window = new Meter.Window(mask);
        finished.owner = null;
        log.submit(finished, ticks, paired);
    }

    void close() {
        Meter.active = null;
        if (window.ticks > 0) flush();
        log.close();
    }
}
