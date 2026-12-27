package io.github.crazynutlz.gtnut.test;

import gregtech.api.graphs.Node;
import gregtech.api.graphs.paths.PowerNodePath;
import gregtech.api.metatileentity.MetaPipeEntity;
import gregtech.api.metatileentity.implementations.MTECable;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.util.ForgeDirection;
import java.util.ArrayList;
import java.util.List;

import static io.github.crazynutlz.gtnut.test.Grid.eq;

/** Compare GT's own PowerNodePath, Lock and AveragePerTickCounter on both call paths. */
final class LiveWires {
    final Grid grid;
    final List<MTECable> wires = new ArrayList<>();
    final List<PowerNodePath> paths = new ArrayList<>();

    LiveWires(boolean patched, int size, int hops) {
        grid = new Grid(patched, size, false, hops);
        install(grid.root);
        for (Grid.Sink sink : grid.sinks) sink.allowance = 128;
    }

    PowerNodePath wire() {
        MTECable cable = new MTECable();
        wires.add(cable);
        PowerNodePath path = new PowerNodePath(new MetaPipeEntity[]{cable});
        eq(path, cable.base.path);
        paths.add(path);
        return path;
    }

    void install(Node node) {
        node.mSelfPath = wire();
        for (int i = 0; i < node.mNeighbourNodes.length; ++i) {
            Node n = node.mNeighbourNodes[i];
            if (n == null) continue;
            PowerNodePath branch = wire();
            node.mNodePaths[i] = branch;
            node.locks[i] = branch.lock;
            if (!(n instanceof Grid.Sink)) install(n);
        }
    }

    int fires() {
        int count = 0;
        for (MTECable wire : wires) count += wire.base.fires;
        return count;
    }

    void equal(LiveWires other) {
        grid.equal(other.grid);
        for (int i = 0; i < paths.size(); ++i) {
            PowerNodePath a = paths.get(i), b = other.paths.get(i);
            eq(wires.get(i).base.fires, other.wires.get(i).base.fires);
            eq(a.lock.isLocked(), b.lock.isLocked());
            eq(a.getAmperage(), b.getAmperage());
            eq(a.getVoltage(), b.getVoltage());
            eq(a.getEnergy(), b.getEnergy());
            eq(a.getAvgEnergy(), b.getAvgEnergy());
            eq(a.getAvgVoltage(), b.getAvgVoltage());
            eq(a.getAvgAmperage(), b.getAvgAmperage());
        }
    }

    static void test() {
        int checks = 0;
        for (int width : new int[]{1, 2, 3}) {
            for (int hops : new int[]{0, 1, 3}) {
                for (int mode = 0; mode < 3; ++mode) {
                    LiveWires a = new LiveWires(false, width, hops);
                    LiveWires b = new LiveWires(true, width, hops);
                    int start = 5000 + checks * 4;
                    for (int j = 0; j < 240; ++j) {
                        MinecraftServer.tick = start + j + (j > 100 ? 62 : 0);
                        long voltage = mode == 1 && j == 65 ? 512 : 32;
                        long amps = mode == 2 && j == 65 ? 96 : 1;
                        for (int k = 0; k < width; ++k) {
                            boolean want = j == 65 || (k + 2 * j) % 5 < 2;
                            a.grid.sinks.get(k).need = b.grid.sinks.get(k).need = want;
                        }
                        eq(a.grid.transfer(ForgeDirection.EAST, voltage, amps),
                                b.grid.transfer(ForgeDirection.EAST, voltage, amps));
                        a.equal(b);
                        checks++;
                    }
                    if ((a.fires() > 0) != (mode != 0))
                        throw new AssertionError("unexercised trip mode " + mode + " fires=" + a.fires());
                }
            }
        }
        System.out.println("PASS " + checks + " GT path pairs, signed counters, voltage/current trips and fire requests");
    }
}
