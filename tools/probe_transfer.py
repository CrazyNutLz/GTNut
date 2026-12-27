"""Targeted lab only. Stop while ME ports are emptying, then resume without the patch."""
from pathlib import Path
from probe_phase import phased
from probe_endurance import replace


def transfer(source, dest):
    out = Path(dest)
    files = phased(source, out)
    ae = out / "AeProbe.java"
    s = ae.read_text("utf8")
    marker = "    AeProbe(int worlds, int lines, int batch) throws Exception {"
    s = replace(s, marker, """    private final int offset;
""" + marker + """
        this(worlds, lines, batch, 0);
    }

    AeProbe(int worlds, int lines, int batch, int offset) throws Exception {
        require(worlds == 16 && lines == 8 && (offset == 0 || offset == 16 || offset == 32), "distinct ME cohorts");
        this.offset = offset;""")
    for name in ("d", "dimension"):
        s = replace(s, "(1100 + " + name + ")", "(1100 + offset + " + name + ")")
    marker = "    void observeStart(int tick) throws Exception {"
    s = replace(s, marker, ORDER + marker)
    ae.write_text(s, "utf8", newline="\n")
    main = out / "Industry15Probe.java"
    s = main.read_text("utf8")
    opening = s.index("    private SharedBus shared;")
    ending = s.index("    @Override public void onDisable()")
    s = s[:opening] + STEP + s[ending:]
    s = replace(s, "                for (World w : Bukkit.getWorlds()) energy(w, true);",
                """                idle = new AeProbe(NETWORKS, LINES, 131072, 32);
                for (World w : Bukkit.getWorlds()) energy(w, true);""")
    s = replace(s, "        String row = ae.checkpoint(w, loading);",
                """        if (loading && idle != null) {
            String prior = idle.checkpoint(w, true);
            if (prior != null) getLogger().info(prior.replace("aeLoaded", "aeIdleLoaded"));
        }
        String row = ae.checkpoint(w, loading);""")
    s = replace(s, "            for (LiveTail tail : tails) tail.audit(-1);", "")
    s = replace(s, "                need(row != null, \"missing shutdown charge\");", """                need(row != null, "missing shutdown charge");
                if (pass == 2) second(d, "aeFreshStopping");
                settled(d, "aeIdleStopping");""")
    s = replace(s, "                if (grids && i < NETWORKS) energy(e.getWorld(), false);",
                """                if (grids && i < NETWORKS) energy(e.getWorld(), false);
                if (pass == 2 && tick >= 810 && i >= NETWORKS && i < 2 * NETWORKS)
                    second(i - NETWORKS, "aeFreshStored");
                if (idle != null && (pass == 2 || tick >= 460) && i >= 32 && i < 48)
                    settled(i - 32, "aeIdleStored");""")
    main.write_text(s, "utf8", newline="\n")
    return files


ORDER = """
    // Read the iteration order and public cost values without updating or rearranging caches.
    void order(int tick) throws Exception {
        require(Bukkit.isPrimaryThread(), "async grid observation");
        int before = 0, after = 0, pathFirst = 0;
        double idle = -1, channel = -1;
        for (int d = 0; d < worlds; d++) {
            Object handle = handle(d);
            for (int j = 0; j < lines; j++) {
                Object grid = get(get(port(handle, j, 0, false), "getProxy"), "getGrid");
                require(grid.getClass().getName().equals("appeng.me.Grid"), "unknown ME implementation");
                Method inspect = grid.getClass().getDeclaredMethod("getCaches");
                inspect.setAccessible(true);
                java.util.Map<?, ?> caches = (java.util.Map<?, ?>) inspect.invoke(grid);
                int energy = -1, schedule = -1, path = -1, pos = 0;
                double used = -1, usage = -1;
                for (Object value : caches.values()) {
                    String name = value.getClass().getSimpleName();
                    if (name.equals("EnergyGridCache")) {
                        energy = pos;
                        used = (Double) get(value, "getIdlePowerUsage");
                    }
                    if (name.equals("PathGridCache")) {
                        path = pos;
                        Method rate = value.getClass().getDeclaredMethod("getChannelPowerUsage");
                        rate.setAccessible(true);
                        usage = (Double) rate.invoke(value);
                    }
                    if (name.equals("TickManagerCache")) schedule = pos;
                    pos++;
                }
                require(energy >= 0 && schedule >= 0 && energy != schedule, "missing cache");
                require(path >= 0 && used >= 0 && usage >= 0, "grid costs unavailable");
                require(idle < 0 || idle == used && channel == usage, "grid costs differ");
                idle = used;
                channel = usage;
                if (path < energy) ++pathFirst;
                if (energy < schedule) ++before;
                else ++after;
            }
        }
        System.out.println("GTNutOrder tick=" + tick + " energyFirst=" + before + " portsFirst=" + after
                + " pathFirst=" + pathFirst + " idle=" + idle + " channel=" + channel + " offset=" + offset);
    }

"""

STEP = """
    private AeProbe fresh, idle;

    private void settled(int d, String event) throws Exception {
        World w = world(d + 32);
        need(w.isChunkLoaded(0, 0), "missing settled grid");
        String row = idle.checkpoint(w, false);
        need(row != null, "missing settled energy");
        getLogger().info(row.replace("NutProbe aeStored ", "NutProbe " + event + " "));
    }

    private void second(int d, String event) throws Exception {
        World w = world(d + NETWORKS);
        need(w.isChunkLoaded(0, 0), "unloaded second cohort");
        String row = fresh.checkpoint(w, false);
        need(row != null, "missing second cohort");
        getLogger().info(row.replace("NutProbe aeStored ", "NutProbe " + event + " "));
    }

    private void step() throws Exception {
        if (tick == 10) GridTrial.checkWeaving();
        if (tick == 20) {
            need(root.getFileName().toString().startsWith("nut-pack-hPM"), "wrong transfer lab");
            regular = new IndustrialProbe(1, 90);
            log("ready pass=" + pass);
        }
        if (tick == 30) Factory.hooks();
        if (tick >= 24 && tick < 88) for (int j = 0; j < 4; ++j) {
            int d = (tick - 24) * 4 + j;
            load(d);
            if (pass == 1) sites[d] = regular.new Site(world(d));
        }
        if (pass == 1 && tick >= 116 && tick < 372) sites[tick - 116].anchorAt(0, 0, true);

        if (pass == 1) {
            if (tick == 395) {
                idle = new AeProbe(NETWORKS, LINES, 131072, 32);
                log("idle " + idle.check(true, 0, false));
            }
            if (tick == 460) idle.supply();
            if (tick == 510) idle.order(tick);
            if (tick == 1100) log("idle " + idle.check(false, tick, true));
        } else {
            if (tick <= 5 || tick == 30 || tick == 32 || tick == 35 || tick == 40) {
                for (int d = 0; d < NETWORKS; ++d) {
                    World w = world(d);
                    need(w.isChunkLoaded(0, 0), "restored ME region missing");
                    String row = ae.checkpoint(w, false);
                    need(row != null, "missing restored ME energy");
                    getLogger().info(row.replace("aeStored", "aeBoot" + tick));
                    settled(d, "aeIdleBoot" + tick);
                }
            }
            if (tick == 100) {
                idle.order(tick);
                ae.order(tick);
                log("idle " + idle.check(false, tick, true));
            }
        }
        // Never refill, replace or write to inventories of the restored cohorts.
        if (pass == 2 && (tick == 100 || tick == 360 || tick == 700 || tick == 1550)) {
            log("restored " + ae.check(false, tick, tick >= 360));
            grids = true;
        }
        if (tick == 750) {
            fresh = new AeProbe(NETWORKS, LINES, 131072, pass == 1 ? 0 : NETWORKS);
            if (pass == 1) ae = fresh;
            log("fresh " + fresh.check(true, 0, false));
        }
        if (tick == 810) {
            fresh.supply();
            grids = true;
        }
        if (tick == 840 || tick == 842 || tick == 844) fresh.order(tick);
        if (tick >= 841 && tick <= 844) fresh.observeStart(tick);
        if (tick == 850 || tick == 1100 || tick == 1200 || tick == 1550)
            log("fresh " + fresh.check(false, tick, tick == 1550));
        if (tick == (pass == 1 ? 1200 : 1600)) {
            done = true;
            log("COMPLETE inFlight=" + (pass == 1) + " pass=" + pass);
        }
    }

"""
