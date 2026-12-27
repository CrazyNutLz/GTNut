package net.minecraftforge.common.util;

public enum ForgeDirection {
    DOWN, UP, NORTH, SOUTH, WEST, EAST, UNKNOWN;
    public static final ForgeDirection[] VALID_DIRECTIONS = {DOWN, UP, NORTH, SOUTH, WEST, EAST};
    public final int flag = 1 << ordinal();
    private static final ForgeDirection[] DIRECTIONS = values();
    public static ForgeDirection getOrientation(int n) {
        return n >= 0 && n < 6 ? DIRECTIONS[n] : UNKNOWN;
    }
}
