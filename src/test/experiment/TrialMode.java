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
    public static int mask;
    private final ThreadMXBean meter = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private final long[] bytes = new long[2800];
    private int tick;
    private long start, owner;
    private Method clock;
    private Object server;

    public static void enable() throws Exception {
        File root = new File(".").getCanonicalFile();
        if (!root.getName().equals("nut-pack-hX") || !root.toString().equals(System.getProperty("nut.lab.root"))
                || !new File(root, ".isolated").isFile() || !Boolean.getBoolean("nut.lab.denseIndustry"))
            throw new IllegalStateException("isolated hX only");
        FMLCommonHandler.instance().bus().register(new TrialMode());
    }

    static int treatment(int n) {
        if (n < 801 || n > 4400) return 3;
        int window = (n - 1) / 400;
        int pair = ((n - 1) / 100) % 4;
        int block = ((n - 1) / 25) % 4;
        int index = (pair + window + (window % 2 == 0 ? block : 3 - block)) & 3;
        return index ^ (index >> 1);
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
            mask = treatment(tick);
            if (tick == 4401) {
                for (int offset = 0; offset < bytes.length; offset += 25) {
                    StringBuilder line = new StringBuilder("GTNutPairs tick=").append(1601 + offset)
                            .append(" mode=").append(treatment(1601 + offset)).append(" bytes=");
                    for (int j = 0; j < 25; j++) line.append(bytes[offset + j]).append(',');
                    System.out.println(line);
                }
            }
            if (tick >= 1601 && tick <= 4400) start = meter.getThreadAllocatedBytes(owner);
        } else {
            if (tick >= 1601 && tick <= 4400) bytes[tick - 1601] = meter.getThreadAllocatedBytes(owner) - start;
            if (tick == 1600 || tick == 4400) {
                if ((Integer) clock.invoke(server) != tick || Thread.currentThread().getId() != owner)
                    throw new IllegalStateException("invalid trial clock or thread");
                System.out.println("GTNutPairs verified=" + tick);
            }
        }
    }
}
