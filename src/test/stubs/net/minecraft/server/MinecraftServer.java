package net.minecraft.server;

public final class MinecraftServer {
    private static final MinecraftServer INSTANCE = new MinecraftServer();
    public static MinecraftServer func_71276_C() { return INSTANCE; }
    public static int tick = 42;
    public int func_71259_af() { return tick; }
}
