package net.minecraftforge.common.util;

public enum ForgeDirection {
    DOWN, UP, NORTH, SOUTH, WEST, EAST, UNKNOWN;
    public static ForgeDirection getOrientation(int n) {
        return n >= 0 && n < 6 ? values()[n] : UNKNOWN;
    }
}
