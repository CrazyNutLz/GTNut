package io.github.crazynutlz.gtnut;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.relauncher.FMLLaunchHandler;
import cpw.mods.fml.relauncher.Side;

import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

/** Late discovery only. No block, item, network, save or world registration. */
@LateMixin
public final class GTNut implements ILateMixinLoader {
    @Override public String getMixinConfig() {
        return "mixins.gtnut.json";
    }

    @Override public List<String> getMixins(Set<String> mods) {
        try {
            if (FMLLaunchHandler.side() != Side.SERVER || !mods.contains("gregtech")
                    || !Compatibility.enabled(System.getProperties(), "enabled")) return off("side, target or switch");
            ModContainer mod = Loader.instance().getIndexedModList().get("gregtech");
            if (mod == null) return off("target unavailable");
            String gt = Compatibility.digest(mod.getSource());
            String uni = Compatibility.digest(Compatibility.archiveOf(ILateMixinLoader.class));
            List<String> mixins = Compatibility.select(true, gt, uni, System.getProperties());
            try (InputStream in = GTNut.class.getResourceAsStream("/gtnut.version");
                 Scanner scanner = new Scanner(in, "US-ASCII")) {
                System.out.println("[GTNut] " + scanner.nextLine() + " GT=" + mod.getVersion()
                        + " knownGT=" + Compatibility.GT.equals(gt) + " knownLoader=" + Compatibility.UNI.equals(uni)
                        + " selected=" + mixins);
            }
            return mixins;
        } catch (Exception | LinkageError e) {
            return off("discovery failed " + e.getClass().getSimpleName());
        }
    }

    private static List<String> off(String why) {
        System.out.println("[GTNut] inactive: " + why);
        return Collections.emptyList();
    }
}
