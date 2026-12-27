package io.github.crazynutlz.gtnut;

import com.sun.management.ThreadMXBean;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;

/** Lab-only paired diagnostic. The distribution builder excludes all test sources. */
public final class TrialMode {
    public static int mask = 3;
    public static long direct, ordered;
    private final ThreadMXBean meter = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private final long[] bytes = new long[2800];
    private final long[][] slices = new long[6][2800], times = new long[256][];
    private int tick;
    private long start, owner;
    private Method clock;
    private Object server;

    public static void enable() throws Exception {
        File root = new File(".").getCanonicalFile();
        if (!root.getName().equals("nut-pack-hP1") || !root.toString().equals(System.getProperty("nut.lab.root"))
                || !new File(root, ".isolated").isFile() || !Boolean.getBoolean("nut.lab.denseIndustry"))
            throw new IllegalStateException("isolated hP1 only");
        FMLCommonHandler.instance().bus().register(new TrialMode());
    }

    static int treatment(int n) {
        if (n >= 4630 && n < 5142) {
            int group = (n - 4630) / 4;
            return ((group ^ (group >>> 1)) & 1) == 0 ? 1 : 3;
        }
        if (n < 801 || n > 4400) return 3;
        int window = (n - 1) / 400;
        int pair = ((n - 1) / 100) % 4;
        int block = ((n - 1) / 25) % 4;
        int index = (pair + window + (window % 2 == 0 ? block : 3 - block)) & 3;
        return index ^ (index >> 1);
    }

    private void bind(boolean recheck) throws Exception {
        java.lang.reflect.Field f = Class.forName("net.minecraft.server.MinecraftServer")
                .getField("worldTickTimes");
        java.util.Map<?, ?> map = (java.util.Map<?, ?>) f.get(server);
        for (int d = 0; d < 256; ++d) {
            long[] data = (long[]) map.get(1100 + d);
            if (data == null || data.length != 100 || recheck && data != times[d])
                throw new IllegalStateException("world reload at " + d);
            times[d] = data;
        }
    }

    private void collect() {
        int index = tick % 100;
        for (int d = 0; d < 256; ++d) {
            long sample = times[d][index];
            if (sample <= 0) throw new IllegalStateException("empty timing");
            int group = d < 8 ? 0 : d < 168 ? 1 : d < 184 ? 2 : 3 + (d - 184) % 3;
            slices[group][tick - 1601] += sample;
        }
    }

    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e) throws Exception {
        if (e.phase == TickEvent.Phase.START) {
            tick++;
            if (tick == 1) {
                Class<?> type = Class.forName("net.minecraft.server.MinecraftServer");
                server = type.getMethod("func_71276_C").invoke(null);
                clock = type.getMethod("func_71259_af");
                owner = Thread.currentThread().getId();
                if (!meter.isThreadAllocatedMemoryEnabled()) throw new IllegalStateException("meter unavailable");
            }
            if (tick == 1590) bind(false);
            if (tick == 1601) direct = ordered = 0;
            if (tick == 4401 || tick == 5142) {
                System.out.println("GTNutVisits at=" + tick + " single=" + direct + " tables=" + ordered);
                direct = ordered = 0;
            }
            mask = treatment(tick);
            if (tick == 4401) {
                for (int offset = 0; offset < bytes.length; offset += 25) {
                    StringBuilder line = new StringBuilder("GTNutPairs tick=").append(1601 + offset)
                            .append(" mode=").append(treatment(1601 + offset)).append(" bytes=");
                    for (int j = 0; j < 25; j++) line.append(bytes[offset + j]).append(',');
                    System.out.println(line);
                    for (int k = 0; k < slices.length; k++) {
                        line.setLength(0);
                        line.append("GTNutSlice tick=").append(1601 + offset).append(" group=").append(k).append(" ns=");
                        for (int j = 0; j < 25; j++) line.append(slices[k][offset + j]).append(',');
                        System.out.println(line);
                    }
                }
            }
            if (tick >= 1601 && tick <= 4400) start = meter.getThreadAllocatedBytes(owner);
        } else {
            if (tick >= 1601 && tick <= 4400) bytes[tick - 1601] = meter.getThreadAllocatedBytes(owner) - start;
            if (tick >= 1601 && tick <= 4400) collect();
            if (tick == 1600 || tick == 4400) {
                bind(true);
                if ((Integer) clock.invoke(server) != tick || Thread.currentThread().getId() != owner)
                    throw new IllegalStateException("invalid trial clock or thread");
                System.out.println("GTNutPairs verified=" + tick);
            }
        }
    }
}
