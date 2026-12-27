package net.minecraftforge.common.util;

public enum ForgeDirection {
    DOWN, UP, NORTH, SOUTH, WEST, EAST, UNKNOWN;
    private static final ForgeDirection[] DIRECTIONS = values();
    public static ForgeDirection getOrientation(int n) {
        return n >= 0 && n < 6 ? DIRECTIONS[n] : UNKNOWN;
    }
}
