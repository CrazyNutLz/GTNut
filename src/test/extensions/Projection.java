import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.zip.ZipFile;
import static org.objectweb.asm.Opcodes.*;

/** No game runtime. Exercise the real coil lifecycle methods on a test
 * battery shell in an isolated process. */
public final class Projection {
    static ClassNode load(byte[] bytes) {
        ClassNode c = new ClassNode();
        new ClassReader(bytes).accept(c, 0);
        return c;
    }
    static void write(ClassNode c) throws Exception {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(writer);
        Files.write(Path.of(c.name + ".class"), writer.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        String coil = "tectech/thing/metaTileEntity/single/MTETeslaCoil.class";
        var target = load(Files.readAllBytes(Path.of(coil)));
        try (ZipFile z = new ZipFile(args[0])) {
            String entry = args[1].equals("base") ? coil : "META-INF/versions/" + args[1] + "/" + coil;
            var source = load(z.getInputStream(z.getEntry(entry)).readAllBytes());
            var names = Set.of("loadNBTData", "onFirstTick", "onRemoval", "getTeslaPosition", "getTeslaDimension",
                    "getTeslaTransmissionCapability", "getTeslaReceptionCapability",
                    "getTeslaTransmissionRange", "getTeslaReceptionCoefficient");
            target.methods.removeIf(m -> names.contains(m.name));
            var selected = source.methods.stream().filter(m -> names.contains(m.name)).toList();
            if (selected.size() != names.size()) throw new AssertionError("lifecycle changed");
            target.methods.addAll(selected);
            write(target);
        }
    }
}
