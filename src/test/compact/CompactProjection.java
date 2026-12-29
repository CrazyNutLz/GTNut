import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.*;
import java.nio.file.*;
import java.util.zip.ZipFile;

/** Keep both GT passes including the original invokedynamic targets.
 * Replace game initialization, slot hashing and unrelated methods only. */
public final class CompactProjection {
    static final String NAME = "gregtech/api/util/GTUtility";
    static void project(byte[] bytes, String name, boolean patched) throws Exception {
        ClassNode raw = new ClassNode(), c = new ClassNode();
        new ClassReader(bytes).accept(raw, 0);
        raw.accept(new ClassRemapper(c, new SimpleRemapper(NAME, name)));
        c.signature = null;
        c.interfaces.clear();
        c.innerClasses.clear();
        c.nestMembers = null;
        c.fields.removeIf(f -> !f.name.equals("slotsSupplier"));
        c.fields.forEach(f -> f.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC);
        c.methods.removeIf(m -> !((m.name.equals("compactInventory") && m.desc.startsWith("(Ljava/util/List;"))
                || m.name.contains("gtnut$") || (m.name.startsWith("lambda$compactInventory$") && !m.name.endsWith("$0"))));
        int calls = 0;
        for (var method : c.methods) if (method.name.equals("compactInventory")) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.name.contains("gtnut$")) ++calls;
            }
        }
        if (calls != (patched ? 2 : 0)) throw new AssertionError("injection count " + calls);
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(out);
        Files.write(Path.of(name + ".class"), out.toByteArray());
    }
    public static void main(String[] args) throws Exception {
        String path = NAME + ".class";
        String prefix = args[1].equals("base") ? "" : "META-INF/versions/" + args[1] + "/";
        try (ZipFile z = new ZipFile(args[0])) {
            project(z.getInputStream(z.getEntry(prefix + path)).readAllBytes(), "Control", false);
            project(Files.readAllBytes(Path.of(path)), "Candidate", true);
        }
    }
}
