package io.github.crazynutlz.gtnut;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/** No packets, content, save hooks or client dependency. */
@Mod(modid = "gtnut", name = "GTNut", version = GTNutMod.VERSION,
        acceptedMinecraftVersions = "[1.7.10]", acceptableRemoteVersions = "*")
public final class GTNutMod {
    public static final String VERSION = "1.3.0-dev.101";
    private Statistics stats;

    @Mod.EventHandler public void started(FMLServerStartedEvent event) {
        if (Statistics.enabled == 0) return;
        String mode = Statistics.compare ? "compare" : Statistics.detail ? "detail" : "history";
        long session = System.currentTimeMillis();
        Path directory = Paths.get("logs", "GTNut");
        try {
            StatsLog.recordRun(directory, session, mode, Statistics.enabled);
        } catch (IOException | RuntimeException | LinkageError e) {
            System.err.println("[GTNutStats] missing session marker: " + e.getClass().getSimpleName());
        }
        NutDiagnostics.mode("history");
        System.out.println("[GTNutStats] mode=" + mode + " mask=" + Statistics.enabled
                + " jvmHistory=logs/CrucibleNut runs=logs/GTNut");
        if (!Statistics.detail) return;
        try {
            stats = new Statistics(Statistics.enabled, Statistics.compare,
                    new StatsLog(directory, 4 * 1024 * 1024, session), System.nanoTime());
            FMLCommonHandler.instance().bus().register(this);
            NutDiagnostics.mode(mode);
            System.out.println("[GTNutStats] mask=" + Statistics.enabled + " passive=1/64 paired="
                    + Statistics.compare + " window=1200 dir=logs/GTNut");
        } catch (RuntimeException | LinkageError e) {
            disable(e);
        }
    }

    @SubscribeEvent public void tick(TickEvent.ServerTickEvent event) {
        if (stats == null) return;
        try {
            if (event.phase == TickEvent.Phase.START) stats.begin();
            else stats.end();
        } catch (RuntimeException | LinkageError e) {
            disable(e);
        }
    }

    private void disable(Throwable error) {
        NutDiagnostics.mode("off");
        Meter.active = null;
        System.err.println("[GTNutStats] disabled: " + error.getClass().getSimpleName());
        close();
    }

    private void close() {
        Statistics old = stats;
        stats = null;
        if (old != null) {
            try { old.close(); }
            catch (RuntimeException | LinkageError ignored) { System.err.println("[GTNutStats] failed to close"); }
        }
    }

    @Mod.EventHandler public void stopping(FMLServerStoppingEvent event) {
        NutDiagnostics.mode("off");
        if (!Statistics.detail) return;
        close();
        try { FMLCommonHandler.instance().bus().unregister(this); }
        catch (RuntimeException | LinkageError ignored) { System.err.println("[GTNutStats] failed to unregister"); }
    }
}
