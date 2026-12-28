package io.github.crazynutlz.gtnut;

import io.github.crazynutlz.gtnut.test.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

public final class StatisticsTest {
    static void control(int feature) throws Exception {
        var w = new Meter.Window(31);
        if (feature < 0) w.observe(111);
        else w.baseline(feature);
        Differential.main(new String[0]);
        MachineChecks.main(new String[]{"true"});
        RecipeChecks.main(new String[]{"true","0"});
        OrderChecks.main(new String[]{"0"});
        Meter.active = null;
        for (int i = 0; i < Meter.ALL; ++i) {
            Meter m = w.rows[i];
            if (feature == -1) {
                System.out.println(Meter.NAMES[i] + " " + m.calls + " " + m.hits + " " + m.work + " " + m.timed);
                assert m.calls >= m.hits && m.hits > 0;
                assert m.timed > 0 && m.timed <= Meter.LIMIT && m.nanos > 0;
                assert m.work > 0;
            } else assert m.calls == 0 && m.hits == 0 && m.work == 0;
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 1) {
            control(Integer.parseInt(args[0]));
            return;
        }
        Path dir = Files.createDirectory(Path.of("config"));
        List<String> selected = List.of("CableMixin", "MachineSlotsMixin");
        assert Statistics.configure(selected, Compatibility.switches(dir.toFile(), new Properties())) == selected;
        assert Statistics.enabled == 5 && !Statistics.detail && !Statistics.compare;
        var all = Compatibility.select(true, Compatibility.GT, Compatibility.UNI, new Properties());
        assert Statistics.configure(all, new Properties()) == all;
        assert Statistics.enabled == 31 && !Statistics.detail && !Statistics.compare;
        var switches = new Properties();
        switches.setProperty("gtnut.detail", "true");
        var mapped = Statistics.configure(all, switches);
        assert Statistics.detail && !Statistics.compare;
        assert mapped.equals(List.of("TraceCableMixin", "TraceDemandMixin", "TraceMachineSlotsMixin",
                "RecipeBackendMixin", "TraceRecipeQueryMixin", "TraceIngredientMixin", "TraceLookupBranchMixin",
                "TraceLookupFrameMixin", "TraceLookupIteratorMixin"));
        Files.createFile(dir.resolve("gtnut-detail.flag"));
        assert Statistics.configure(selected, Compatibility.switches(dir.toFile(), new Properties()))
                .equals(List.of("TraceCableMixin", "TraceMachineSlotsMixin"));
        assert Statistics.enabled == 5 && Statistics.detail && !Statistics.compare;
        Files.delete(dir.resolve("gtnut-detail.flag"));
        Files.createFile(dir.resolve("gtnut-compare.flag"));
        Statistics.configure(selected, Compatibility.switches(dir.toFile(), new Properties()));
        assert Statistics.enabled == 5 && Statistics.detail && Statistics.compare;
        Files.createFile(dir.resolve("gtnut-disable-stats.flag"));
        assert Statistics.configure(selected, Compatibility.switches(dir.toFile(), switches)) == selected;
        assert Statistics.enabled == 0 && !Statistics.detail && !Statistics.compare;
        assert Statistics.configure(List.of(), switches).isEmpty();
        assert Statistics.enabled == 0 && !Statistics.detail && !Statistics.compare;
        // Cover every optimization subset under all eight combinations
        // of the three statistics switches, including demand without power.
        for (int mask = 0; mask < 32; ++mask) {
            for (int flags = 0; flags < 8; ++flags) {
                var opts = new Properties();
                for (int i = 0; i < Meter.ALL; i++) {
                    if ((mask & 1 << i) == 0) opts.setProperty("gtnut." + Meter.NAMES[i], "false");
                }
                if ((flags & 1) != 0) opts.setProperty("gtnut.detail", "true");
                if ((flags & 2) != 0) opts.setProperty("gtnut.compare", "true");
                if ((flags & 4) != 0) opts.setProperty("gtnut.stats", "false");
                var plain = Compatibility.select(true, Compatibility.GT, Compatibility.UNI, opts);
                var actual = Statistics.configure(plain, opts);
                int valid = (flags & 4) != 0 ? 0 : (mask & 1) == 0 ? mask & ~2 : mask;
                boolean traced = valid != 0 && (flags & 3) != 0;
                assert Statistics.enabled == valid && Statistics.detail == traced;
                assert Statistics.compare == (traced && (flags & 2) != 0);
                assert actual.size() == plain.size();
                if (!traced) assert actual == plain;
                for (int i = 0; i < plain.size(); i++) {
                    String id = plain.get(i);
                    assert actual.get(i).equals(traced && !id.equals("RecipeBackendMixin") ? "Trace" + id : id);
                }
            }
        }
        var w = new Meter.Window(31);
        w.observe(1234);
        // No per-call draw on the ordinary variant. Detailed gates operate
        // on whole transfers (not individual demand answers) and slot queries.
        int power = 0, slots = 0;
        for (int i = 0; i < 160000; i++) {
            if (Meter.current(Meter.POWER).admit(Meter.POWER)) ++power;
            if (Meter.current(Meter.SLOTS).admit(Meter.SLOTS)) ++slots;
        }
        assert power > 9300 && power < 10700 && slots > 39000 && slots < 41000;
        AtomicBoolean ignored = new AtomicBoolean();
        Thread other = new Thread(() -> ignored.set(Meter.current(Meter.POWER) == null));
        other.start();
        other.join();
        assert ignored.get();
        for (int i = 0; i < Meter.ALL; i++) {
            Meter row = Meter.current(i);
            for (int j = 0; j < 100000; j++) {
                row.attempt();
                long start = row.hit(i);
                if (start != 0) row.finish(start);
            }
            assert row.timed == Meter.LIMIT && row.capped > 0;
        }
        for (int i = 0; i <= Meter.ALL; ++i) {
            w.baseline(i);
            for (int j = 0; j < Meter.ALL; ++j)
                assert Meter.current(j) == (i == j || i == Meter.ALL ? Meter.ORIGINAL : null);
        }
        Meter.active = null;
        Path logs = dir.resolve("session");
        StatsLog.recordRun(logs, 123456, "history", 31);
        var marker = Files.readAllLines(logs.resolve("runs-v1.csv"));
        assert marker.size() == 2 && (marker.get(0) + "\n").equals(StatsLog.RUN_HEADER);
        assert marker.get(1).contains(",123456,history,31,");
        assert !Files.exists(logs.resolve("stats-v1.csv"));
        assert Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.getName().equals("GTNut-stats"));
        StatsLog sink = new StatsLog(logs, 1 << 20, 123456);
        var stats = new Statistics(31, true, sink, 100);
        int paired = 0, observed = 0;
        for (int i = 0; i < 3500; ++i) {
            stats.begin();
            if (Meter.active != null) {
                if (Meter.active.control < 0) observed++;
                else {
                    assert i >= 1200;
                    paired++;
                }
            }
            stats.end();
            assert Meter.active == null;
        }
        stats.close();
        var rows = Files.readAllLines(logs.resolve("stats-v1.csv"));
        assert rows.size() == 19 && observed > 10 && paired > 10;
        int seen = 0, controls = 0;
        for (String row : rows.subList(1, rows.size())) {
            String[] fields = row.split(",");
            assert fields.length == 21 && fields[20].equals("0");
            if (fields[7].equals("all")) seen += Integer.parseInt(fields[5]);
            controls += Integer.parseInt(fields[15]);
        }
        assert seen == observed && controls == paired;
        Path rot = dir.resolve("rotation");
        sink = new StatsLog(rot, StatsLog.HEADER.length() + 8, 123456);
        for (int i = 0; i < 9; i++) sink.append("row=" + i + "\n");
        sink.close();
        try (var files = Files.list(rot)) { assert files.count() == 4; }
        assert Files.readString(rot.resolve("stats-v1.3.csv")).equals(StatsLog.HEADER + "row=5\n");
        var bad = Files.writeString(rot.resolve("stats-v1.csv"), "unknown");
        sink = new StatsLog(rot, 10000, 123456);
        sink.submit(new Meter.Window(31), 1, false);
        sink.close();
        assert sink.failed && Files.readString(bad).equals("unknown");
        System.out.println("PASS telemetry caps, main-thread guard, markers, random pairs, tail, rotation and expected I/O failure");
    }
}
