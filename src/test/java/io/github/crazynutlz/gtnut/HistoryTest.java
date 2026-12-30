package io.github.crazynutlz.gtnut;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/** Exercise the actual mod callbacks with the target FML on the class path. No world or live bus. */
public final class HistoryTest {
    private static boolean writer() {
        return Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().equals("GTNut-stats"));
    }

    public static void main(String[] args) throws Exception {
        var mod = new GTNutMod();
        assert NutDiagnostics.class.getMethod("nutSnapshotV1").invoke(null) == null;
        NutDiagnostics.inactive("discovery failed PRIVATE_MARKER");
        assert NutDiagnostics.nutSnapshotV1().contains("\"reason\":\"discovery_failed\"");
        assert !NutDiagnostics.nutSnapshotV1().contains("PRIVATE_MARKER");
        var opts = new Properties();
        var selected = Compatibility.select(true, Compatibility.GT, Compatibility.UNI, opts);
        assert selected.size() == 9;
        Path run = Path.of("logs/GTNut/runs-v1.csv");
        opts.setProperty("gtnut.stats", "false");
        opts.setProperty("gtnut.detail", "true");
        assert Statistics.configure(selected, opts) == selected;
        mod.started(null);
        mod.stopping(null);
        assert !Files.exists(run) && !writer();

        assert Statistics.configure(selected, new Properties()) == selected;
        assert Statistics.enabled == 31 && !Statistics.detail && !Statistics.compare;
        NutDiagnostics.selected(selected, "5.09.54.265", true, true, Compatibility.TST, Statistics.enabled);
        mod.started(null);
        var info = com.google.gson.JsonParser.parseString(NutDiagnostics.nutSnapshotV1()).getAsJsonObject();
        assert info.get("source").getAsString().equals("gt");
        assert info.get("version").getAsString().equals(GTNutMod.VERSION);
        assert info.get("knownTST").getAsBoolean() && info.get("mask").getAsInt() == 31;
        assert info.get("mode").getAsString().equals("history") && !info.has("sampledTicks");
        assert info.getAsJsonArray("features").size() == selected.size();
        // No live bus or tick event in this fixture. Would throw if stats was constructed.
        var field = GTNutMod.class.getDeclaredField("stats");
        field.setAccessible(true);
        assert field.get(mod) == null;
        mod.tick(null);
        mod.stopping(null);
        assert !writer();
        var rows = Files.readAllLines(run);
        assert rows.size() == 2 && rows.get(1).startsWith(GTNutMod.VERSION + ",")
                && rows.get(1).endsWith(",history,31,1200,true,true,10");
        assert !Files.exists(run.resolveSibling("stats-v1.csv"));

        if (System.getProperty("os.name").startsWith("Windows")) {
            try (var channel = java.nio.channels.FileChannel.open(run, java.nio.file.StandardOpenOption.WRITE);
                 var held = channel.lock()) {
                assert held.isValid();
                mod.started(null);
                mod.stopping(null);
            }
            assert rows.equals(Files.readAllLines(run)) && !writer();
        }
        Files.writeString(run, "unrelated");
        mod.started(null);
        mod.stopping(null);
        assert Files.readString(run).equals("unrelated") && !writer();
        assert Statistics.configure(List.of(), opts).isEmpty();
        NutDiagnostics.selected(List.of(), "x\"\nSECRET", false, true, "", 0);
        String off = NutDiagnostics.nutSnapshotV1();
        assert !off.contains("SECRET") && !off.contains("knownTST") && off.contains("\"mode\":\"off\"");
        NutDiagnostics.selected(List.of("bad\"name"), "1", false, true, "", 0);
        assert NutDiagnostics.nutSnapshotV1() == null;
        System.out.println("PASS GT diagnostics with real history callback, disabled and hostile metadata");
        System.out.println("PASS mod callbacks, stats disabled, history only, no worker and marker failure");
    }
}
