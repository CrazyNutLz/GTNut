package nut.test;

import static nut.test.IndustrialProbe.require;

/**
 * Isolated continuation after the standard 6000-tick exercise. Refill from
 * outside, leave progress, generation, transfer, filtering and crafting to GT.
 */
final class Endurance {
    static final int BEGIN = 6400, PERIOD = 1280, CYCLES = 15, STOP = 26400;
    private long verified;
    private int worlds, blast, initial;

    void step(int tick, Factory factory, IndustrialProbe.Site[] sites, int[] saves) throws Exception {
        int total = 32 + CYCLES * 8;
        int elapsed = tick - BEGIN;
        if (elapsed >= 0 && elapsed < CYCLES * PERIOD) {
            int phase = elapsed % PERIOD;
            int round = elapsed / PERIOD;
            int d = phase % 256;
            if (d < 168) {
                IndustrialProbe.Site site = sites[d];
                if (phase < 256) {
                    require(site.target == 32 + round * 8, "supply clock");
                    int amount = site.audit(true);
                    require(amount == site.target * (d < 8 ? 360 : 90), "unfinished batch " + d);
                    if (round == 0) initial += amount;
                    site.supply(false);
                } else {
                    site.topUpSteam();
                }
            }
            for (int k = elapsed % Factory.STEP; k < factory.all.length; k += Factory.STEP)
                factory.all[k].supply();
            if (phase >= PERIOD / 2 && phase < PERIOD / 2 + Factory.WORLDS)
                sample(factory, phase - PERIOD / 2, round + 1, false);
            if (phase == PERIOD - 1)
                System.out.println("GTNutCycle step=" + (round + 1) + " planned=" + (40 + round * 8));
        }
        int settled = elapsed - CYCLES * PERIOD;
        if (settled >= 0 && settled < 168) {
            IndustrialProbe.Site site = sites[settled];
            int amount = site.audit(true);
            require(site.target == total && amount == total * (settled < 8 ? 360 : 90), "final LV batch");
            require(site.blastProgress(false) == 7200, "incomplete blast " + settled);
            verified += amount;
            ++blast;
        }
        int part = tick - 26000;
        if (part >= 0 && part < Factory.WORLDS) sample(factory, part, CYCLES + 1, true);
        if (part >= 0 && part < 256) {
            require(saves[part] >= 60, "save gap " + part);
            ++worlds;
        }
        if (tick == STOP) {
            require(worlds == 256 && blast == 168 && initial == 552960 && verified == total * 17280L,
                    "unfinished endurance run");
            System.out.println("GTNutEndurance worlds=" + worlds + " initial=" + initial + " finished=" + verified
                    + " blast=" + blast + " rounds=" + CYCLES);
        }
    }

    private void sample(Factory factory, int d, int round, boolean end) throws Exception {
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < Factory.WIDTH; k++)
            factory.all[d * Factory.WIDTH + k].check(s, end ? 3 : 4);
        System.out.println("GTNutSteady d=" + d + " round=" + round + " ticks=" + factory.ticks
                + " eut=" + factory.eut + " snapshot=" + s);
    }
}
