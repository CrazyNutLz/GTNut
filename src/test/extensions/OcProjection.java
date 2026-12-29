import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.zip.ZipFile;

import static org.objectweb.asm.Opcodes.*;

/** Make the real cleanup and state writer executable on a fresh, synthetic
 * filesystem. Only the test copy has its server path and bootstrap replaced. */
public final class OcProjection {
    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toRealPath();
        if (!root.equals(Path.of(args[1]).toRealPath())) throw new AssertionError("unexpected cwd");
        try (ZipFile z = new ZipFile(args[0])) {
            String entry = "li/cil/oc/common/SaveHandler$.class";
            var cls = Projection.load(z.getInputStream(z.getEntry(entry)).readAllBytes());
            var fields = Set.of("MODULE$", "li$cil$oc$common$SaveHandler$$uuidRegex",
                    "li$cil$oc$common$SaveHandler$$TimeToHoldOntoOldSaves", "chunkDirs");
            cls.fields.removeIf(f -> !fields.contains(f.name));
            var methods = Set.of("<init>", "<clinit>", "savePath", "statePath", "cleanSaveData");
            cls.methods.removeIf(m -> !methods.contains(m.name) && !fields.contains(m.name));
            if (cls.fields.size() != 4 || cls.methods.size() != 8) throw new AssertionError("OC layout");
            for (MethodNode m : cls.methods) {
                if (m.name.equals("savePath")) {
                    m.instructions.clear();
                    m.localVariables = null;
                    m.tryCatchBlocks.clear();
                    m.visitTypeInsn(NEW, "java/io/File");
                    m.visitInsn(DUP);
                    m.visitLdcInsn("oc-synthetic");
                    m.visitMethodInsn(INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/lang/String;)V", false);
                    m.visitInsn(ARETURN);
                }
                if (m.name.equals("<init>")) {
                    m.localVariables = null;
                    m.tryCatchBlocks.clear();
                    boolean remove = false;
                    for (var insn : m.instructions.toArray()) {
                        if (remove) m.instructions.remove(insn);
                        if (insn.getOpcode() == PUTFIELD) {
                            String name = ((FieldInsnNode) insn).name;
                            if (name.endsWith("TimeToHoldOntoOldSaves")) remove = true;
                            if (name.equals("stateSaveHandler")) remove = false;
                            if (name.equals("chunkDirs")) remove = true;
                        }
                    }
                    m.visitInsn(RETURN);
                }
            }
            Projection.write(cls);
        }
        // Two public coordinates are the only MC fields read by SaveDataEntry.
        String pair = "net/minecraft/world/ChunkCoordIntPair";
        var wc = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        wc.visit(V1_8, ACC_PUBLIC | ACC_SUPER, pair, null, "java/lang/Object", null);
        for (String name : new String[]{"field_77276_a", "field_77275_b"})
            wc.visitField(ACC_PUBLIC, name, "I", null, null).visitEnd();
        var ctor = wc.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        wc.visitEnd();
        Path f = root.resolve(pair + ".class");
        Files.createDirectories(f.getParent());
        Files.write(f, wc.toByteArray());
    }
}
