package io.github.crazynutlz.gtnut;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.relauncher.FMLLaunchHandler;
import cpw.mods.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.Properties;

/** Late discovery only. No block, item, network, save or world registration. */
@LateMixin
public final class GTNut implements ILateMixinLoader {
    @Override public String getMixinConfig() {
        return "mixins.gtnut.json";
    }

    @Override public List<String> getMixins(Set<String> mods) {
        try {
            if (FMLLaunchHandler.side() != Side.SERVER || !mods.contains("gregtech")) return off("side or target");
            Properties settings = Compatibility.switches(Loader.instance().getConfigDir(), System.getProperties());
            if (!Compatibility.enabled(settings, "enabled")) return off("master disabled or config unavailable");
            ModContainer mod = Loader.instance().getIndexedModList().get("gregtech");
            if (mod == null) return off("target unavailable");
            String gt = Compatibility.digest(mod.getSource());
            String uni = Compatibility.digest(Compatibility.archiveOf(ILateMixinLoader.class));
            List<String> mixins = Compatibility.select(true, gt, uni, settings);
            mixins = Statistics.configure(mixins, settings);
            mixins = Compatibility.extensions(mixins, gt, uni, settings);
            String tst = arraySource(mods, settings);
            if (Compatibility.supportsArray(gt, uni, tst, settings)) {
                mixins = new ArrayList<>(mixins);
                mixins.add("EmptyArraySlotMixin");
            }
            System.out.println("[GTNut] " + GTNutMod.VERSION + " GT=" + mod.getVersion()
                    + " knownGT=" + Compatibility.GT.equals(gt) + " knownLoader=" + Compatibility.UNI.equals(uni)
                    + " knownTST=" + Compatibility.TST.equals(tst) + " selected=" + mixins);
            return mixins;
        } catch (Exception | LinkageError e) {
            return off("discovery failed " + e.getClass().getSimpleName());
        }
    }

    // A missing, disabled or changed TST must not disable unrelated GT fixes.
    private static String arraySource(Set<String> mods, Properties settings) {
        if (!mods.contains("TwistSpaceTechnology") || !Compatibility.enabled(settings, "array")) return "";
        try {
            ModContainer mod = Loader.instance().getIndexedModList().get("TwistSpaceTechnology");
            return mod == null ? "" : Compatibility.digest(mod.getSource());
        } catch (Exception | LinkageError e) {
            return "";
        }
    }

    private static List<String> off(String why) {
        Statistics.enabled = 0;
        Statistics.detail = Statistics.compare = false;
        System.out.println("[GTNut] inactive: " + why);
        return Collections.emptyList();
    }
}
