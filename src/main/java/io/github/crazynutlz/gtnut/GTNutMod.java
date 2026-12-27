package io.github.crazynutlz.gtnut;

import cpw.mods.fml.common.Mod;

/**
 * A regular discovery entry lets JarJar publish this archive's @LateMixin.
 * No mod events, packets, content, save hooks or client dependency.
 */
@Mod(modid = "gtnut", name = "GTNut", version = GTNutMod.VERSION,
        acceptedMinecraftVersions = "[1.7.10]", acceptableRemoteVersions = "*")
public final class GTNutMod {
    public static final String VERSION = "1.0.0-dev.24";
}
