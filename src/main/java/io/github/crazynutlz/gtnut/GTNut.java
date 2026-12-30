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
            String tst = optionalSource(mods, "TwistSpaceTechnology", Compatibility.enabled(settings, "array"));
            if (Compatibility.supportsArray(gt, uni, tst, settings)) {
                mixins = new ArrayList<>(mixins);
                mixins.add("EmptyArraySlotMixin");
            }
            String wr = optionalSource(mods, "WR-CBE|Core", "true".equals(settings.getProperty("gtnut.frequency")));
            if (Compatibility.supportsFrequency(gt, uni, wr, settings)) {
                mixins = new ArrayList<>(mixins);
                mixins.add("FrequencyReadMixin");
            }
            String oc = optionalSource(mods, "OpenComputers", "true".equals(settings.getProperty("gtnut.ocSweep")));
            if (Compatibility.supportsOcSweep(gt, uni, oc, settings)) {
                mixins = new ArrayList<>(mixins);
                mixins.add("OcSweepMixin");
            }
            String version = mod.getVersion();
            System.out.println("[GTNut] " + GTNutMod.VERSION + " GT=" + version
                    + " knownGT=" + Compatibility.GT.equals(gt) + " knownLoader=" + Compatibility.UNI.equals(uni)
                    + " knownTST=" + Compatibility.TST.equals(tst) + " selected=" + mixins);
            NutDiagnostics.selected(mixins, version, Compatibility.GT.equals(gt),
                    Compatibility.UNI.equals(uni), tst, Statistics.enabled);
            return mixins;
        } catch (Exception | LinkageError e) {
            return off("discovery failed " + e.getClass().getSimpleName());
        }
    }

    // Optional integrations are independent, even when their archives cannot be read.
    private static String optionalSource(Set<String> mods, String id, boolean active) {
        if (!active || !mods.contains(id)) return "";
        try {
            ModContainer mod = Loader.instance().getIndexedModList().get(id);
            return mod == null ? "" : Compatibility.digest(mod.getSource());
        } catch (Exception | LinkageError e) {
            return "";
        }
    }

    private static List<String> off(String why) {
        Statistics.enabled = 0;
        Statistics.detail = Statistics.compare = false;
        System.out.println("[GTNut] inactive: " + why);
        NutDiagnostics.inactive(why);
        return Collections.emptyList();
    }
}
