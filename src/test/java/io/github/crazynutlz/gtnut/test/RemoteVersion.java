package io.github.crazynutlz.gtnut.test;

import cpw.mods.fml.common.DummyModContainer;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.ModMetadata;
import cpw.mods.fml.common.discovery.ASMDataTable;
import cpw.mods.fml.common.network.internal.NetworkModHolder;
import cpw.mods.fml.relauncher.Side;
import io.github.crazynutlz.gtnut.GTNutMod;

import java.util.Map;

/** Only test the target core's version gate. No world, connections or player data. */
public final class RemoteVersion {
    public static void main(String[] args) throws ReflectiveOperationException {
        // No LaunchWrapper in this fixture. Only supply the log side normally set during startup.
        var side = cpw.mods.fml.relauncher.FMLRelaunchLog.class.getDeclaredField("side");
        side.setAccessible(true);
        side.set(null, Side.SERVER);
        Mod entry = GTNutMod.class.getAnnotation(Mod.class);
        if (!"gtnut".equals(entry.modid()) || !"*".equals(entry.acceptableRemoteVersions()))
            throw new AssertionError("unexpected registration");
        ModMetadata metadata = new ModMetadata();
        metadata.modId = entry.modid();
        metadata.version = entry.version();
        metadata.name = entry.name();
        DummyModContainer descriptor = new DummyModContainer(metadata);
        NetworkModHolder gate = new NetworkModHolder(descriptor, GTNutMod.class, entry.acceptableRemoteVersions(),
                new ASMDataTable());
        gate.testVanillaAcceptance();
        if (!gate.acceptsVanilla(Side.CLIENT) || !gate.check(Map.of("gregtech", "5.09.54.265"), Side.CLIENT))
            throw new AssertionError("missing server-only mod on client");
        System.out.println("PASS core FML accepts remote version list without GTNut");
    }
}
