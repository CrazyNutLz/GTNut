package io.github.crazynutlz.gtnut;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** No reference to any class in the target mod during discovery. */
public final class Compatibility {
    static final String GT = "b969e11625a0298416a75b6e39703da795233edb71cb66f25fb9bbf654d75528";
    static final String UNI = "ad0ea4f92daf7bf7ec5c10e16258425e47929126954aea5d80df69ce26cd7318";

    static final String TST = "fe77b83ad87cac816e820908ed9a0b580f70f387a4103ea1cdce0535136aa530";
    static final String WR = "71f52cd25d993bb5523d779461ad0168c7f89ed44181846e368f8a1eaa7ce192";
    static final String OC = "06ebdccfb5801748a455adfd53b2197d848b48b1711e1f2c22dc4dd5645f7d56";

    private Compatibility() {}

    static String digest(File file) throws IOException, NoSuchAlgorithmException {
        if (file == null || !file.isFile()) return "";
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file.toPath())) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) hash.update(buf, 0, n);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : hash.digest()) hex.append(Integer.toHexString((b & 255) | 256).substring(1));
        return hex.toString();
    }

    static File archiveOf(Class<?> type) throws Exception {
        URL resource = type.getResource("/" + type.getName().replace('.', '/') + ".class");
        if (resource == null || !"jar".equals(resource.getProtocol())) return null;
        URI source = ((JarURLConnection) resource.openConnection()).getJarFileURL().toURI();
        return "file".equals(source.getScheme()) && source.getAuthority() == null ? new File(source) : null;
    }

    // The reviewed core launcher need not accept additional JVM options.
    // Optional marker files have no contents. Discovery never creates them.
    static Properties switches(File configDir, Properties jvm) {
        Properties effective = new Properties(jvm);
        if (configDir == null || !Files.isDirectory(configDir.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            effective.setProperty("gtnut.enabled", "false");
            return effective;
        }
        Path config = configDir.toPath();
        disableIfPresent(config, effective, "enabled", "gtnut-disable.flag");
        disableIfPresent(config, effective, "power", "gtnut-disable-power.flag");
        disableIfPresent(config, effective, "slots", "gtnut-disable-slots.flag");
        disableIfPresent(config, effective, "demand", "gtnut-disable-demand.flag");
        disableIfPresent(config, effective, "recipes", "gtnut-disable-recipes.flag");
        disableIfPresent(config, effective, "emptyHistory", "gtnut-disable-empty-history.flag");
        disableIfPresent(config, effective, "streams", "gtnut-disable-streams.flag");
        disableIfPresent(config, effective, "order", "gtnut-disable-order.flag");
        disableIfPresent(config, effective, "tesla", "gtnut-disable-tesla.flag");
        disableIfPresent(config, effective, "array", "gtnut-disable-array.flag");
        disableIfPresent(config, effective, "compact", "gtnut-disable-compact.flag");
        disableIfPresent(config, effective, "frequency", "gtnut-disable-frequency.flag");
        disableIfPresent(config, effective, "ocSweep", "gtnut-disable-oc-sweep.flag");
        disableIfPresent(config, effective, "stats", "gtnut-disable-stats.flag");
        if (Files.isRegularFile(config.resolve("gtnut-detail.flag"), LinkOption.NOFOLLOW_LINKS)) {
            effective.setProperty("gtnut.detail", "true");
        }
        if (Files.isRegularFile(config.resolve("gtnut-compare.flag"), LinkOption.NOFOLLOW_LINKS)) {
            effective.setProperty("gtnut.compare", "true");
        }
        return effective;
    }

    private static void disableIfPresent(Path directory, Properties settings, String key, String file) {
        if (!Files.notExists(directory.resolve(file), LinkOption.NOFOLLOW_LINKS)) {
            settings.setProperty("gtnut." + key, "false");
        }
    }

    static boolean enabled(Properties settings, String key) {
        return "true".equals(settings.getProperty("gtnut." + key, "true"));
    }

    // These extensions are independent of the five original measurement bits.
    static List<String> extensions(List<String> base, String gt, String uni, Properties settings) {
        if (!GT.equals(gt) || !UNI.equals(uni) || !enabled(settings, "enabled")
                || !"21".equals(System.getProperty("java.specification.version"))) return base;
        List<String> result = new ArrayList<>(base);
        if (enabled(settings, "tesla")) result.add("TeslaRegistrationMixin");
        if (enabled(settings, "compact")) result.add("CompactMixin");
        if ("true".equals(settings.getProperty("gtnut.emptyHistory"))) result.add("EmptyHistoryMixin");
        if (enabled(settings, "recipes") && enabled(settings, "streams")) result.add("RecipeStreamMixin");
        return result;
    }

    static boolean supportsArray(String gt, String uni, String tst, Properties settings) {
        return GT.equals(gt) && UNI.equals(uni) && TST.equals(tst)
                && "21".equals(System.getProperty("java.specification.version"))
                && enabled(settings, "enabled") && enabled(settings, "array");
    }

    static boolean supportsOcSweep(String gt, String uni, String oc, Properties settings) {
        return GT.equals(gt) && UNI.equals(uni) && OC.equals(oc)
                && "21".equals(System.getProperty("java.specification.version"))
                && enabled(settings, "enabled") && "true".equals(settings.getProperty("gtnut.ocSweep"))
                && OcSweep.available();
    }

    static boolean supportsFrequency(String gt, String uni, String wr, Properties settings) {
        return GT.equals(gt) && UNI.equals(uni) && WR.equals(wr)
                && "21".equals(System.getProperty("java.specification.version"))
                && enabled(settings, "enabled") && "true".equals(settings.getProperty("gtnut.frequency"));
    }

    static List<String> select(boolean server, String gt, String uni, Properties settings) {
        if (!server || !GT.equals(gt) || !UNI.equals(uni) || !enabled(settings, "enabled")) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        if (enabled(settings, "power")) {
            result.add("CableMixin");
            if (enabled(settings, "demand")) result.add("DemandMixin");
        }
        if (enabled(settings, "slots")) result.add("MachineSlotsMixin");
        // The continuation after a memo miss preserves the evaluated order
        // of the Java 21 stream pipeline used by the verified server.
        if (enabled(settings, "recipes") && "21".equals(System.getProperty("java.specification.version"))) {
            result.add("RecipeBackendMixin");
            result.add("RecipeQueryMixin");
        }
        if (enabled(settings, "order")) {
            result.add("IngredientMixin");
            result.add("LookupBranchMixin");
            result.add("LookupFrameMixin");
            result.add("LookupIteratorMixin");
        }
        return result;
    }
}
