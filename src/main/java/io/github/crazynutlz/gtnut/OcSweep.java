package io.github.crazynutlz.gtnut;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;

/** Optional integration. Discovery must also work on a server without the
 * new batch API or without Crucible. Never retry a submitted operation. */
public final class OcSweep {
    private OcSweep() {}

    private static final MethodHandle SUBMIT = find();

    private static MethodHandle find() {
        try {
            Class<?> type = Class.forName("net.minecraftforge.cauldron.configuration.WorldSaveBatch",
                    false, OcSweep.class.getClassLoader());
            return MethodHandles.publicLookup().findStatic(type, "submitOcSweep",
                    MethodType.methodType(Future.class, ScheduledExecutorService.class, Runnable.class));
        } catch (ReflectiveOperationException | SecurityException | LinkageError e) {
            return null;
        }
    }

    static boolean available() { return SUBMIT != null; }

    public static Future<?> submit(ScheduledExecutorService pool, Runnable sweep) {
        if (SUBMIT == null) return pool.submit(sweep);
        try {
            return (Future<?>) SUBMIT.invokeExact(pool, sweep);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
}
