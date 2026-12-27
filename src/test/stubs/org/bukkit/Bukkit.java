package org.bukkit;

public final class Bukkit {
    private static final Thread MAIN = Thread.currentThread();
    public static boolean isPrimaryThread() { return Thread.currentThread() == MAIN; }
}
