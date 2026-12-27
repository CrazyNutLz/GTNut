package io.github.crazynutlz.gtnut;

import gregtech.api.enums.GTValues;
import gregtech.api.graphs.Node;
import gregtech.api.graphs.consumers.ConsumerNode;
import gregtech.api.graphs.consumers.NodeGTBaseMetaTile;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.server.MinecraftServer;

/**
 * Opt-in research. Only negative answers for full, unmodified buffers are
 * eligible. GT sees a fresh ordered list for every dispatch. The graph is
 * held weakly by its first consumer. Tiles never point back to a graph.
 */
public final class DemandGrid {
    static final int MIN = 24;
    private static final int MAX = 8192;
    private static final Node[] EMPTY = new Node[0];
    private static volatile boolean concurrent;
    private static volatile long owner;

    public interface Head {
        DemandGrid gtnut$grid();
        void gtnut$remember(DemandGrid grid);
    }

    public interface Buffer {
        int gtnut$inspect(Page page, int position);
        void gtnut$forget();
    }

    /** One bit per recipient. A set bit always requires a live check. */
    public static final class Page {
        private long dirty = -1L;
        public void invalidate(int position) { dirty |= 1L << position; }
    }

    public static final int UNKNOWN = -1, FULL = 0, BLOCKED = 1, READY = 2;

    private final ConsumerNode[] order;
    private final Page[] pages;
    private final long[] voltage;
    private int tick;
    private boolean unsupported;

    private DemandGrid(ArrayList<ConsumerNode> list, int now) {
        order = list.toArray(new ConsumerNode[list.size()]);
        pages = new Page[(order.length + 63) >>> 6];
        for (int i = 0; i < pages.length; i++) pages[i] = new Page();
        voltage = GTValues.V.clone();
        tick = now;
        for (ConsumerNode n : order) {
            if (n == null || n.getClass() != NodeGTBaseMetaTile.class
                    || !(n.mTileEntity instanceof Buffer) || n.mTileEntity.getClass() != BaseMetaTileEntity.class) {
                unsupported = true;
                break;
            }
        }
    }

    private boolean matches(ArrayList<ConsumerNode> sinks) {
        if (order.length != sinks.size()) return false;
        for (int i = 0; i < order.length; i++) if (sinks.get(i) != order[i]) return false;
        return Arrays.equals(voltage, GTValues.V);
    }

    // Revocations occur at the PUTFIELD sites, after any reentrant dirty
    // callback. A foreign writer permanently retires the shortcut in this JVM.
    public static void revoke(Object target) {
        long active = owner;
        if (active == 0 || concurrent) return;
        if (Thread.currentThread().getId() != active) {
            concurrent = true;
            return;
        }
        if (target instanceof Buffer) ((Buffer) target).gtnut$forget();
    }

    private static boolean primary() {
        try { return org.bukkit.Bukkit.isPrimaryThread(); }
        catch (LinkageError | RuntimeException unavailable) { return false; }
    }

    static Node[] recheck(ArrayList<ConsumerNode> sinks) {
        if (sinks.size() > MAX || concurrent || !primary()) return null;
        if (owner == 0) owner = Thread.currentThread().getId();
        if (owner != Thread.currentThread().getId()) return null;
        Head anchor = (Head) sinks.get(0);
        DemandGrid grid = anchor.gtnut$grid();
        if (grid != null && grid.unsupported) return null;
        int now = MinecraftServer.func_71276_C().func_71259_af();
        if (grid == null || !grid.matches(sinks)) {
            grid = new DemandGrid(sinks, now);
            anchor.gtnut$remember(grid);
            if (grid.unsupported) return null;
        }
        return grid.select(now);
    }

    private Node[] select(int now) {
        if (tick != now) {
            tick = now;
            for (Page page : pages) page.dirty = -1L;
        }
        Node[] result = EMPTY;
        int found = 0;
        for (int i = 0; i < pages.length; ++i) {
            Page page = pages[i];
            long bits = page.dirty;
            while (bits != 0) {
                int slot = (i << 6) + Long.numberOfTrailingZeros(bits);
                if (slot >= order.length) {
                    page.dirty &= ~bits;
                    break;
                }
                bits &= bits - 1;
                ConsumerNode sink = order[slot];
                int status = ((Buffer) sink.mTileEntity).gtnut$inspect(page, slot);
                if (status == UNKNOWN) {
                    unsupported = true;
                    return null;
                }
                if (status == FULL) page.dirty &= ~(1L << slot);
                if (status == READY) {
                    if (found == 0) result = new Node[order.length - slot];
                    result[found++] = sink;
                }
            }
        }
        return concurrent ? null : result;
    }
}
