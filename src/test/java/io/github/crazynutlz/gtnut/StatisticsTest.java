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
            if (feature < 0) {
                System.out.println(Meter.NAMES[i] + " " + m.calls + " " + m.hits + " " + m.work + " " + m.timed);
                assert m.calls >= m.hits && m.hits > 0;
                assert m.timed > 0 && m.timed <= 128 && m.nanos > 0;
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
        Statistics.configure(selected, Compatibility.switches(dir.toFile(), new Properties()));
        assert Statistics.enabled == 5 && !Statistics.compare;
        Files.createFile(dir.resolve("gtnut-compare.flag"));
        Statistics.configure(selected, Compatibility.switches(dir.toFile(), new Properties()));
        assert Statistics.enabled == 5 && Statistics.compare;
        Files.createFile(dir.resolve("gtnut-disable-stats.flag"));
        Statistics.configure(selected, Compatibility.switches(dir.toFile(), new Properties()));
        assert Statistics.enabled == 0 && !Statistics.compare;
        var w = new Meter.Window(31);
        w.observe(1234);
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
            assert row.timed == 128 && row.capped > 0;
        }
        for (int i = 0; i <= Meter.ALL; ++i) {
            w.baseline(i);
            for (int j = 0; j < Meter.ALL; ++j)
                assert Meter.current(j) == (i == j || i == Meter.ALL ? Meter.ORIGINAL : null);
        }
        Meter.active = null;
        Path logs = dir.resolve("session");
        StatsLog sink = new StatsLog(logs, 1 << 20);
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
        sink = new StatsLog(rot, StatsLog.HEADER.length() + 8);
        for (int i = 0; i < 9; i++) sink.append("row=" + i + "\n");
        sink.close();
        try (var files = Files.list(rot)) { assert files.count() == 4; }
        assert Files.readString(rot.resolve("stats-v1.3.csv")).equals(StatsLog.HEADER + "row=5\n");
        var bad = Files.writeString(rot.resolve("stats-v1.csv"), "unknown");
        sink = new StatsLog(rot, 10000);
        sink.submit(new Meter.Window(31), 1, false);
        sink.close();
        assert sink.failed && Files.readString(bad).equals("unknown");
        System.out.println("PASS telemetry caps, main-thread guard, markers, random pairs, tail, rotation and expected I/O failure");
    }
}
