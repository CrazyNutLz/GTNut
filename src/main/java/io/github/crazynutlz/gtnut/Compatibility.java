package io.github.crazynutlz.gtnut;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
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

    static boolean enabled(Properties settings, String key) {
        return "true".equals(settings.getProperty("gtnut." + key, "true"));
    }

    static List<String> select(boolean server, String gt, String uni, Properties settings) {
        if (!server || !GT.equals(gt) || !UNI.equals(uni) || !enabled(settings, "enabled")) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        if (enabled(settings, "power")) result.add("CableMixin");
        if (enabled(settings, "slots")) result.add("MachineSlotsMixin");
        return result;
    }
}
