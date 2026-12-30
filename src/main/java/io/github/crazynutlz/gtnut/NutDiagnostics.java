package io.github.crazynutlz.gtnut;

import java.util.Collections;
import java.util.List;

/**
 * Read-only view of this JVM's selection. No dependency on a bridge, game objects,
 * network traversal, logging, or per-call probes. A selected mixin is not a hit.
 */
public final class NutDiagnostics {
    private static volatile String selection;
    private static volatile String stats = "";

    private NutDiagnostics() {}

    /** The read time and original selection time deliberately have different meanings. */
    public static String nutSnapshotV1() {
        String current = selection;
        return current == null ? null : current + stats + ",\"sampledAtMs\":" + System.currentTimeMillis() + "}";
    }

    static void inactive(String why) {
        String reason = "side or target".equals(why) ? "side_or_target"
                : "target unavailable".equals(why) ? "target_unavailable"
                : "master disabled or config unavailable".equals(why) ? "disabled_or_config" : "discovery_failed";
        stats = ",\"mode\":\"off\",\"compare\":false";
        selection = prefix(Collections.<String>emptyList(), null) + ",\"reason\":\"" + reason + "\"";
    }

    static void mode(String mode) {
        // Only component constants reach the JSON, never error messages or configuration strings.
        if (!"history".equals(mode) && !"compare".equals(mode) && !"detail".equals(mode)) mode = "off";
        stats = ",\"mode\":\"" + mode + "\",\"compare\":" + "compare".equals(mode);
    }

    static void selected(List<String> mixins, String target, boolean known, boolean loader,
                         String tst, int mask) {
        stats = "";
        if (mask == 0) mode("off");
        String json = prefix(mixins, target);
        if (json == null) {
            selection = null;
            return;
        }
        selection = json + ",\"knownGT\":" + known + ",\"knownLoader\":" + loader
                + (tst.isEmpty() ? "" : ",\"knownTST\":" + Compatibility.TST.equals(tst))
                + ",\"mask\":" + mask
                + (mixins.isEmpty() ? ",\"reason\":\"no_selection\"" : "");
    }

    private static String prefix(List<String> features, String target) {
        // Called once at discovery. Bound both lengths and alphabet before serialization.
        if (features.size() > 64) return null;
        StringBuilder b = new StringBuilder(512).append("{\"v\":1,\"source\":\"gt\",\"version\":\"")
                .append(GTNutMod.VERSION).append("\",\"selectedAtMs\":").append(System.currentTimeMillis());
        if (target != null && target.matches("[A-Za-z0-9_.+-]{1,64}"))
            b.append(",\"targetVersion\":\"").append(target).append('"');
        b.append(",\"features\":[");
        boolean first = true;
        for (String feature : features) {
            if (feature == null || !feature.matches("[A-Za-z0-9_.-]{1,64}")) return null;
            if (!first) b.append(',');
            b.append('"').append(feature).append('"');
            first = false;
        }
        return b.append(']').toString();
    }
}
