package io.github.crazynutlz.gtnut;

import gregtech.api.graphs.Node;
import gregtech.api.graphs.consumers.ConsumerNode;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Optional CPU replay. Exercise selection and actual EU setters, without routing or world calls. */
public final class GridReplay {
    static volatile long result;

    static long window(List<ArrayList<ConsumerNode>> worlds, int emitters, int step, int count, boolean indexed) {
        long hash = 1;
        for (int t = 0; t < count; t++) {
            ++MinecraftServer.tick;
            for (var list : worlds) {
                for (int i = 0; i < list.size(); i++) {
                    BaseMetaTileEntity b = (BaseMetaTileEntity) list.get(i).mTileEntity;
                    b.mAcceptedAmperes = 0;
                    if (step > 0 && i % step == 0)
                        b.mMetaTileEntity.setEUVar(b.mStoredEnergy - 4);
                }
                for (int j = 0; j < emitters; j++) {
                    Node[] selected;
                    if (indexed) {
                        selected = DemandGrid.recheck(list);
                        if (selected == null) throw new AssertionError("inactive proof");
                    } else {
                        int n = 0, left = list.size();
                        selected = null;
                        for (ConsumerNode sink : list) {
                            if (EnergyTargets.wants(sink)) {
                                if (n == 0) selected = new Node[left];
                                selected[n++] = sink;
                            }
                            left--;
                        }
                    }
                    if (selected == null || selected.length == 0) continue;
                    for (Node node : selected) {
                        if (node == null) break;
                        hash = hash * 997 + node.mNodeValue;
                    }
                    BaseMetaTileEntity b = (BaseMetaTileEntity) selected[0].mTileEntity;
                    b.mMetaTileEntity.setEUVar(b.mStoredEnergy + 32);
                    b.mAcceptedAmperes++;
                }
            }
        }
        result = hash;
        return hash;
    }

    private static List<ArrayList<ConsumerNode>> sites(int n, int width) {
        var list = new ArrayList<ArrayList<ConsumerNode>>();
        for (int i = 0; i < n; i++) list.add(GridChecks.network(width));
        return list;
    }

    private static void sample(int n, int width, int emitters, int step) {
        var a = sites(n, width);
        var b = sites(n, width);
        long[] flat = new long[7], fast = new long[7];
        int reps = Math.max(15, 1_800_000 / (n * width * emitters));
        for (int i = -2; i < flat.length; i++) {
            boolean first = i % 2 == 0;
            long start = System.nanoTime();
            long x = window(first ? a : b, emitters, step, reps, first);
            long mid = System.nanoTime();
            long y = window(first ? b : a, emitters, step, reps, !first);
            long end = System.nanoTime();
            if (x != y) throw new AssertionError("selection drift");
            if (i >= 0) {
                flat[i] = (first ? end - mid : mid - start) / reps;
                fast[i] = (first ? mid - start : end - mid) / reps;
            }
        }
        Arrays.sort(flat);
        Arrays.sort(fast);
        System.out.printf("bus %d n=%d senders=%d step=%d live=%.3f watched=%.3f saved=%+.1f%%%n",
                n, width, emitters, step, flat[3] / 1e6, fast[3] / 1e6, 100.0 - 100.0 * fast[3] / flat[3]);
    }

    public static void main(String[] args) {
        for (int i = 0; i < 5; ++i) {
            var warm = sites(10, 96);
            for (boolean indexed : new boolean[]{true, false}) {
                window(warm, 40, 1, 64, indexed);
                window(warm, 40, 0, 96, indexed);
            }
        }
        for (int step : new int[]{0, 10, 1}) sample(24, 80, 40, step);
        for (int e : new int[]{1, 4, 8, 32, 64}) sample(16, 256, e, 8);
        sample(16, 256, 64, 1);
        sample(10, 1024, 128, 16);
    }
}
