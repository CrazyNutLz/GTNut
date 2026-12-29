package com.gtnewhorizon.structurelib.util;
public record Vec3Impl(int x, int y, int z) {
    public double distanceSq(Vec3Impl other) {
        return Math.pow(x - other.x, 2) + Math.pow(y - other.y, 2) + Math.pow(z - other.z, 2);
    }
}
