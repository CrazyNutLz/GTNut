package nut.test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import static nut.test.IndustrialProbe.*;

/**
 * One shared bus spanning three chunks in each of 72 otherwise unoccupied
 * anchored worlds. No calls into tick, graph or energy setters. The only
 * supplies are steam through fill() and a real inventory batch.
 */
final class SharedBus {
    private static final int N = 72, WIDTH = 40, COUNT = 32, START = 1284, Y = 188;
    private final IndustrialProbe kit;
    private final IndustrialProbe.Machine wire;
    private final Object north, up, cobble;
    private final boolean fresh;
    private final Line[] lines = new Line[N];

    SharedBus(IndustrialProbe kit, boolean fresh) throws Exception {
        this.kit = kit;
        this.fresh = fresh;
        Class<?> prefixes = type("gregtech.api.enums.OrePrefixes");
        Object material = field(type("gregtech.api.enums.Materials"), "SuperconductorMV");
        wire = kit.new Machine(type("gregtech.api.util.GTOreDictUnificator")
                .getMethod("get", prefixes, Object.class, long.class)
                .invoke(null, field(prefixes, "wireGt16"), material, 1L));
        require((Long) read(wire.prototype, "mAmperage") >= WIDTH
                && (Long) read(wire.prototype, "mVoltage") >= 32
                && (Long) read(wire.prototype, "mCableLossPerMeter") == 0, "lossless wire required");
        north = field(kit.side, "NORTH");
        up = field(kit.side, "UP");
        cobble = kit.item.getMethod("func_150899_d", int.class).invoke(null, 4);
        System.out.println("GTNutBus wire=" + wire.id + " sinks=" + kit.furnace.prototype.getClass().getName()
                + " sources=" + kit.turbine.prototype.getClass().getName() + " fuel=" + kit.fuelPerUse
                + "/" + kit.euPerUse);
    }

    private Object meta(Object t) throws Exception { return get(t, "getMetaTileEntity"); }
    private long eu(Object t) throws Exception { return (Long) get(meta(t), "getEUVar"); }

    private int steam(Object t) throws Exception {
        Object fluid = read(meta(t), "mFluid");
        return fluid == null ? 0 : (Integer) read(fluid, "amount");
    }

    private void link(Object pipe, Object side, boolean wanted) throws Exception {
        Object cable = meta(pipe);
        Method connected = cable.getClass().getMethod("isConnectedAtSide", kit.side);
        if (fresh && (Boolean) connected.invoke(cable, side) != wanted) {
            cable.getClass().getMethod(wanted ? "connect" : "disconnect", kit.side).invoke(cable, side);
        }
        require((Boolean) connected.invoke(cable, side) == wanted, "shared wire connection");
    }

    final class Line {
        final int d;
        final World world;
        final Object[] sources = new Object[WIDTH], pipes = new Object[WIDTH], loads = new Object[2 * WIDTH];
        final int[] delivered = new int[WIDTH];
        final long[] timing = new long[4 * WIDTH];
        long prev = -1;

        Line(int d) throws Exception {
            this.d = d;
            world = Bukkit.getWorld("PERSONAL_DIM_" + (START + d));
            require(Bukkit.isPrimaryThread() && world.getPlayers().isEmpty()
                    && world.isChunkLoaded(-1, 0) && world.isChunkLoaded(0, 0)
                    && world.isChunkLoaded(1, 0), "unloaded bus");
            Object h = get(world, "getHandle");
            for (int j = 0; j < WIDTH; j++) {
                int x = j - 12;
                sources[j] = kit.turbine.at(h, x, Y, 9, fresh, north);
                for (int k = 0; k < 2; k++) {
                    Object t = loads[2 * j + k] = kit.furnace.at(h, x, Y + k, 7 + k, fresh, kit.east);
                    if (fresh) {
                        Object m = meta(t);
                        m.getClass().getMethod("setMainFacing", kit.side).invoke(m, kit.west);
                        require(eu(t) == 0 && kit.count(t, kit.input, 4) == 0 && kit.count(t, kit.output, 1) == 0,
                                "precharged load");
                    }
                }
                pipes[j] = wire.at(h, x, Y, 8, fresh, null);
                if (fresh) require(eu(sources[j]) == 0 && steam(sources[j]) == 0, "precharged source");
            }
            for (int j = 0; j < WIDTH; j++) {
                link(pipes[j], north, true);
                link(pipes[j], up, true);
                link(pipes[j], kit.south, true);
                if (j > 0) link(pipes[j], kit.west, true);
                if (j + 1 < WIDTH) link(pipes[j], kit.east, true);
            }
        }

        int batch(int k) {
            return d % 3 == 2 || d % 3 == 1 && k % 10 == 0 ? COUNT : 0;
        }

        void split(boolean close) throws Exception {
            link(pipes[11], kit.east, close);
            link(pipes[12], kit.west, close);
        }

        void feed() throws Exception {
            for (int k = 0; k < loads.length; k++) {
                if (batch(k) != 0) kit.set.invoke(loads[k], kit.input, kit.stack
                        .getConstructor(kit.item, int.class, int.class).newInstance(cobble, batch(k), 0));
            }
        }

        void fill() throws Exception {
            for (int j = 0; j < WIDTH; j++) {
                Object t = sources[j];
                int amount = STEAM - steam(t);
                require(amount >= 0, "bad tank");
                if (amount == 0) continue;
                int n = (Integer) t.getClass().getMethod("fill", kit.side, kit.fluid, boolean.class)
                        .invoke(t, kit.west, kit.steam.invoke(null, (long) amount), true);
                require(n == amount, "refused steam");
                delivered[j] += n;
            }
        }

        void audit(int round) throws Exception {
            long now = world.getFullTime();
            int index = 0;
            for (Object[] family : new Object[][]{sources, pipes, loads}) {
                for (Object t : family) {
                    long v = (Long) get(t, "getTimer");
                    require(prev < 0 || v - timing[index] == now - prev, "shared grid clock " + d + "/" + index);
                    timing[index++] = v;
                }
            }
            prev = now;
            long packets = 0, total = 0;
            int made = 0, working = 0, live = 0;
            StringBuilder values = new StringBuilder();
            Object shared = null;
            for (int j = 0; j < WIDTH; j++) {
                Object g = sources[j], node = get(pipes[j], "getNode");
                require(node != null, "no graph " + d + "/" + j);
                Object list = read(node, "mConsumers");
                if (j == 0) shared = list;
                require(shared == list && list.getClass() == ArrayList.class
                        && ((List<?>) list).size() == loads.length, "bus fanout " + d + "/" + j
                        + " n=" + ((List<?>) list).size());
                if ((Boolean) read(node, "mHadVoltage")) live++;
                int left = steam(g);
                long stored = eu(g);
                require(left >= 0 && left <= STEAM && stored >= 0 && (Long) get(g, "getOutputVoltage") == 32,
                        "bad source");
                if (fresh) {
                    int used = delivered[j] - left;
                    long debit = (long) (used / kit.fuelPerUse) * kit.euPerUse - stored;
                    require(used >= 0 && used % kit.fuelPerUse == 0 && debit >= 0 && debit % 33 == 0,
                            "bad source debit " + d + "/" + j);
                    packets += debit / 33;
                }
                values.append(left).append('/').append(stored).append(';');
            }
            for (int k = 0; k < loads.length; ++k) {
                Object t = loads[k];
                int queued = kit.count(t, kit.input, 4), out = kit.count(t, kit.output, 1);
                int at = (Integer) get(t, "getProgress"), max = (Integer) get(t, "getMaxProgress");
                long charge = eu(t);
                require((max == 0 ? at == 0 : max == 128 && at >= 0 && at <= max)
                        && charge >= 0 && charge < 2080 && queued + out + (max == 0 ? 0 : 1) == batch(k),
                        "bus balance " + d + "/" + k + " q=" + queued + " out=" + out + " at=" + at
                        + "/" + max + " charge=" + charge);
                if (round == 3 || !fresh)
                    require(out == batch(k) && charge == 2048, "unfinished bus " + d + "/" + k);
                total += charge + out * 512L + at * 4L;
                made += out;
                if (max != 0) working++;
                values.append(queued).append('/').append(out).append('/').append(at).append('/')
                        .append(max).append('/').append(charge).append(';');
            }
            System.out.println("GTNutBus d=" + d + " round=" + round + " packets=" + packets
                    + " bill=" + total + " active=" + live + " made=" + made + " working=" + working
                    + " snapshot=" + values);
            require(!fresh || packets * 32 == total, "shared bus EU balance " + d);
        }
    }

    void step(int tick) throws Exception {
        int at = tick - (fresh ? 402 : 145);
        if (at >= 0 && at < N) lines[at] = new Line(at);
        if (fresh) {
            // One world per tick. Keep generator priority and GT accounting intact.
            int offset = tick - 655;
            if (offset >= 0 && tick < 5470 && offset % 96 < N) lines[offset % 96].fill();
            if (tick >= 940 && tick < 940 + N) lines[tick - 940].feed();
            if (tick == 1190 || tick == 1280) {
                for (int i = 0; i < 3; ++i) lines[i].split(tick == 1280);
            }
        }
        int start = fresh ? 1480 : 450;
        if (tick >= start && tick < start + N) lines[tick - start].audit(1);
        start = fresh ? 4480 : 950;
        if (tick >= start && tick < start + N) lines[tick - start].audit(2);
        start = fresh ? 5520 : 1430;
        if (tick >= start && tick < start + N) lines[tick - start].audit(3);
    }
}
