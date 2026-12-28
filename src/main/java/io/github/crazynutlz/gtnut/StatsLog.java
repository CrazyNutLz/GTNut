package io.github.crazynutlz.gtnut;

import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One bounded queue, no game calls. Drop telemetry instead of blocking a tick. */
final class StatsLog {
    static final String HEADER = "version,sessionMs,endMs,endTick,ticks,sampledTicks,paired,feature,enabled,"
            + "calls,hits,work,timed,ns,capped,pairs,originalNs,normalNs,wins,sumSquaresMs,dropped\n";
    private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(2), task -> {
                Thread t = new Thread(task, "GTNut-stats");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
    private final long session = System.currentTimeMillis();
    private final Path directory;
    private final int limit;
    private int dropped;
    volatile boolean failed;

    StatsLog(Path directory, int limit) {
        this.directory = directory;
        this.limit = limit;
        writer.prestartCoreThread();
    }

    void submit(Meter.Window window, long tick, boolean paired) {
        if (failed) return;
        long now = System.currentTimeMillis();
        int lost = dropped;
        try {
            writer.execute(() -> {
                if (failed) return;
                try {
                    StringBuilder lines = new StringBuilder(1024);
                    for (int i = 0; i < window.rows.length; ++i) {
                        Meter row = window.rows[i];
                        lines.append(GTNutMod.VERSION).append(',').append(session).append(',').append(now)
                                .append(',').append(tick).append(',').append(window.ticks).append(',')
                                .append(window.samples).append(',').append(paired).append(',').append(Meter.NAMES[i])
                                .append(',').append(i == Meter.ALL || (window.mask & 1 << i) != 0)
                                .append(',').append(row.calls).append(',').append(row.hits).append(',').append(row.work)
                                .append(',').append(row.timed).append(',').append(row.nanos).append(',').append(row.capped)
                                .append(',').append(row.pairs).append(',').append(row.originalNs).append(',').append(row.normalNs)
                                .append(',').append(row.wins).append(',').append(row.sumSquaresMs).append(',').append(lost).append('\n');
                    }
                    append(lines.toString());
                } catch (IOException | RuntimeException error) {
                    failed = true;
                    System.err.println("[GTNutStats] recording stopped: " + error.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException busy) {
            ++dropped;
        }
    }

    private Path file(int number) {
        return directory.resolve("stats-v1" + (number == 0 ? "" : "." + number) + ".csv");
    }

    private static void ensure(Path dir) throws IOException {
        if (Files.notExists(dir, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(dir);
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS) || !dir.toAbsolutePath().normalize().equals(dir.toRealPath()))
            throw new IOException("unexpected log path");
    }

    private static long size(Path f) throws IOException {
        if (Files.notExists(f, LinkOption.NOFOLLOW_LINKS)) return 0;
        if (!Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)) throw new IOException("unexpected file");
        long n = Files.size(f);
        if (n != 0) {
            try (InputStream input = new BufferedInputStream(Files.newInputStream(f, LinkOption.NOFOLLOW_LINKS))) {
                for (byte b : HEADER.getBytes(StandardCharsets.US_ASCII))
                    if (input.read() != b) throw new IOException("foreign header");
            }
        }
        return n;
    }

    void append(String data) throws IOException {
        ensure(directory.getParent());
        ensure(directory);
        long length = size(file(0));
        if (length + data.length() > limit) {
            for (int i = 1; i <= 3; i++) size(file(i));
            for (int i = 2; i >= 0; --i) {
                if (Files.exists(file(i), LinkOption.NOFOLLOW_LINKS))
                    Files.move(file(i), file(i + 1), StandardCopyOption.REPLACE_EXISTING);
            }
            length = 0;
        }
        Files.write(file(0), ((length == 0 ? HEADER : "") + data).getBytes(StandardCharsets.US_ASCII),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND, LinkOption.NOFOLLOW_LINKS);
    }

    void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(300, TimeUnit.MILLISECONDS))
                System.err.println("[GTNutStats] final window still pending");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
