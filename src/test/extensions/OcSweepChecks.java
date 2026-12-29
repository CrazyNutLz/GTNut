import net.minecraftforge.cauldron.configuration.WorldSaveBatch;
import net.minecraft.world.ChunkCoordIntPair;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;

/** Actual OC submissions, filtering, deletion and device state writes. Only
 * coordinates, bootstrap and the server's root directory are synthetic. */
public final class OcSweepChecks {
    static final Path ROOT = Path.of("oc-synthetic");
    static final byte[] FILE = new byte[]{4, 2, 1};
    static final FileTime OLD = FileTime.fromMillis(1_600_000_000_000L);
    static final String BASE = "li.cil.oc.common.SaveHandler$";
    static Constructor<?> entry;
    static Object submitter;
    static Method apply;

    static Path volume(int i) {
        return ROOT.resolve(new UUID(0, i + 1).toString());
    }

    static void check(boolean ok, Object message) {
        if (!ok) throw new AssertionError(message);
    }

    static void setup(int disks) throws Exception {
        Files.createDirectory(ROOT);
        Files.setLastModifiedTime(Files.createDirectory(ROOT.resolve("metadata")), OLD);
        for (int i = 0; i < disks; i++) {
            Files.write(Files.createDirectory(volume(i)).resolve("payload"), FILE, StandardOpenOption.CREATE_NEW);
            Files.setLastModifiedTime(volume(i), OLD);
        }
        Files.createDirectory(volume(disks + 1));
        Class<?> handler = Class.forName(BASE);
        Object singleton = handler.getField("MODULE$").get(null);
        check(ROOT.toFile().equals(handler.getMethod("savePath").invoke(singleton)), "unexpected savePath");
        entry = Class.forName(BASE + "SaveDataEntry").getConstructor(byte[].class,
                ChunkCoordIntPair.class, String.class, int.class);
        Class<?> callback = Class.forName(BASE + "$anonfun$onWorldSave$1");
        submitter = callback.getConstructor().newInstance();
        apply = callback.getMethod("apply", ScheduledExecutorService.class);
    }

    static String counters(WorldSaveBatch batch, boolean expect, int n) throws Exception {
        Object q = null;
        try {
            Field field = WorldSaveBatch.class.getDeclaredField("sweeps");
            field.setAccessible(true);
            q = field.get(batch);
        } catch (NoSuchFieldException olderCore) {
            check(!expect, olderCore);
        }
        check((q != null) == expect, "OC integration " + expect);
        if (q == null) return "requests=" + n + " folded=0";
        Field requests = q.getClass().getDeclaredField("requests");
        Field folded = q.getClass().getDeclaredField("folded");
        requests.setAccessible(true);
        folded.setAccessible(true);
        check(requests.getInt(q) == n && folded.getInt(q) <= n - 2, "first or last missing");
        return "requests=" + n + " folded=" + folded.getInt(q);
    }

    static byte[] payload(int id, int i) {
        return ByteBuffer.allocate(1024).putInt(id).putInt(i).putLong(i * 123456789L).array();
    }

    static void checkRound(int id, boolean enabled, boolean api, int disks, int worlds, long spread)
            throws Exception {
        System.setProperty("gtnut.ocSweep", Boolean.toString(enabled));
        Files.setLastModifiedTime(Files.createDirectory(volume(disks)), OLD);
        Files.setLastModifiedTime(volume(disks + 1), FileTime.fromMillis(System.currentTimeMillis()));
        var q = new ScheduledThreadPoolExecutor(1);
        var work = new ArrayList<Future<?>>();
        var tasks = new ArrayList<Runnable>();
        for (int i = 0; i < worlds; ++i) {
            var pos = new ChunkCoordIntPair();
            pos.field_77276_a = 4;
            pos.field_77275_b = -7;
            tasks.add((Runnable) entry.newInstance(payload(id, i), pos, "state.bin", -i));
        }
        String counts;
        long start = System.nanoTime(), queued, written, end;
        try {
            try (var batch = new WorldSaveBatch(true, new Object())) {
                for (int i = 0; i < worlds; i++) {
                    long until = start + spread * i / worlds;
                    while (spread > 0 && System.nanoTime() < until) LockSupport.parkNanos(until - System.nanoTime());
                    batch.expectTickets(new Object());
                    work.add(q.submit(tasks.get(i)));
                    work.add((Future<?>) apply.invoke(submitter, q));
                    batch.expectTickets(null);
                }
                batch.complete();
                counts = counters(batch, enabled && api, worlds);
            }
            queued = System.nanoTime();
            // OC load waits on the corresponding state write, not the last global cleanup.
            work.get(work.size() - 2).get(120, TimeUnit.SECONDS);
            written = System.nanoTime();
            for (Future<?> f : work) f.get(120, TimeUnit.SECONDS);
            end = System.nanoTime();
        } finally {
            q.shutdown();
            check(q.awaitTermination(120, TimeUnit.SECONDS), "queue stuck");
        }
        for (int i = 0; i < worlds; i++) {
            Path path = ROOT.resolve("state").resolve(Integer.toString(-i)).resolve("4.-7/state.bin");
            check(Arrays.equals(payload(id, i), Files.readAllBytes(path)), "device " + i);
        }
        for (int i = 0; i < disks; i++)
            check(Arrays.equals(FILE, Files.readAllBytes(volume(i).resolve("payload"))), "disk " + i);
        check(Files.isDirectory(ROOT.resolve("metadata")), "unrelated folder");
        check(Files.notExists(volume(disks)) && Files.isDirectory(volume(disks + 1)), "retention");
        System.out.printf(Locale.ROOT,
                "PASS OC round=%d enabled=%s api=%s volumes=%d writes=%d %s dispatchMs=%.3f waitMs=%.3f totalMs=%.3f%n",
                id, enabled, api, disks + 2, worlds, counts, (queued - start) / 1e6, (written - queued) / 1e6, (end - start) / 1e6);
    }

    public static void main(String[] args) throws Exception {
        if (!Path.of("").toRealPath().equals(Path.of(args[0]).toRealPath())) throw new AssertionError("cwd");
        System.setProperty("nut.saveTimings", "false");
        boolean api = Boolean.parseBoolean(args[1]), bench = Boolean.parseBoolean(args[2]);
        int disks = bench ? 344 : 14;
        System.out.println("OC submitter=" + args[3]);
        setup(disks);
        checkRound(0, false, api, disks, 8, 0);
        checkRound(1, true, api, disks, 32, 0);
        if (bench) {
            check(api, "benchmark requires Crucible Nut OC support");
            boolean[] order = {false, true, true, false, false, true, true, false};
            for (int i = 0; i < order.length; ++i)
                checkRound(i + 2, order[i], api, disks, 312, 1_050_000_000L);
        }
    }
}
