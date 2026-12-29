package io.github.crazynutlz.gtnut.test;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.LocalVariablesSorter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.zip.ZipFile;

/** Preserve selected GT bytecodes, substituting constructors, access levels and irrelevant ancestors. */
final class MachineProjection implements Opcodes {
    static final String META = "gregtech/api/metatileentity/";
    static final String BLOCK = META + "BaseMetaTileEntity";
    static final String IMPL = META + "implementations/";
    static final String TURBINE = "gregtech/common/tileentities/generators/MTESteamTurbine";

    final ZipFile jar;
    final Path root;
    final String overlay;
    final boolean sorted;

    MachineProjection(ZipFile jar, Path root, String overlay, boolean sorted) {
        this.jar = jar;
        this.root = root;
        this.overlay = overlay;
        this.sorted = sorted;
    }

    private static HashSet<String> names(String s) {
        return new HashSet<>(s.isEmpty() ? List.of() : List.of(s.split(" ")));
    }

    void project(String path, String parent, String wantedFields, String wantedMethods) throws Exception {
        String file = path + ".class";
        String selected = jar.getEntry(overlay + file) != null ? overlay + file : file;
        ClassNode src = new ClassNode();
        new ClassReader(jar.getInputStream(jar.getEntry(selected))).accept(src, sorted ? ClassReader.EXPAND_FRAMES : 0);
        if (path.equals(BLOCK)) historyContract(src);
        ClassWriter out = new ClassWriter(0);
        out.visit(src.version, ACC_PUBLIC, path, null, parent, null);
        var init = out.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, parent, "<init>", "()V", false);
        var fields = names(wantedFields);
        var methods = names(wantedMethods);
        for (var f : src.fields) {
            if (!fields.remove(f.name)) continue;
            f.access = ACC_PUBLIC;
            if (f.name.equals("mActiveEUInputs") || f.name.equals("mActiveEUOutputs")) {
                f.access |= ACC_FINAL;
                init.visitVarInsn(ALOAD, 0);
                init.visitIntInsn(BIPUSH, 6);
                init.visitIntInsn(NEWARRAY, T_BOOLEAN);
                init.visitFieldInsn(PUTFIELD, path, f.name, f.desc);
            }
            f.accept(out);
        }
        init.visitInsn(RETURN);
        init.visitMaxs(2, 1);
        init.visitEnd();
        for (var m : src.methods) {
            if (!methods.remove(m.name)) continue;
            if (m.name.equals("updateActiveEUIOFaces"))
                m.access = ACC_PUBLIC;
            if (sorted) {
                var copy = new MethodNode(m.access, m.name, m.desc, null, null);
                m.accept(new LocalVariablesSorter(m.access, m.desc, copy));
                copy.accept(out);
            } else m.accept(out);
            if (m.name.equals("updateActiveEUIOFaces") || m.name.equals("updateAvgEUIO")) {
                m.access = ACC_PUBLIC;
                m.name = "original" + m.name;
                m.accept(out);
            }
        }
        if (path.equals(BLOCK)) {
            bridge(out, "tickAverages", "updateAvgEUIO");
            bridge(out, "startMeter", "ensureAverageEUArrays");
        }
        if (!fields.isEmpty() || !methods.isEmpty()) throw new AssertionError(path + " " + fields + methods);
        out.visitEnd();
        Path dest = root.resolve(file);
        Files.createDirectories(dest.getParent());
        Files.write(dest, out.toByteArray());
    }

    // Review both release layers before extending this allow-list. The
    // pin is the runtime gate. These checks flag new callers for review.
    private static void historyContract(ClassNode src) {
        var writers = names("injectEnergyUnits handleEUOutput drainEnergyUnits drawEnergy updateAvgEUIO");
        var readers = names("<init> ensureAverageEUArrays getAverageElectricInput getAverageElectricOutput");
        for (var method : src.methods) {
            boolean ready = false;
            for (var insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.equals(BLOCK) && call.name.equals("ensureAverageEUArrays")) {
                    ready = true;
                }
                if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                        && field.owner.equals(BLOCK) && field.name.startsWith("mAverageEU")
                        && !(readers.contains(method.name) || ready && writers.contains(method.name))) {
                    throw new AssertionError("unreviewed EU ring access: " + method.name);
                }
            }
            if (ready && !writers.remove(method.name)) throw new AssertionError(method.name);
        }
        if (!writers.isEmpty()) throw new AssertionError(writers);
    }

    private static void bridge(ClassWriter out, String name, String method) {
        var b = out.visitMethod(ACC_PUBLIC, name, "()V", null, null);
        b.visitCode();
        b.visitVarInsn(ALOAD, 0);
        b.visitMethodInsn(INVOKESPECIAL, BLOCK, method, "()V", false);
        b.visitInsn(RETURN);
        b.visitMaxs(1, 1);
        b.visitEnd();
    }

    void make() throws Exception {
        String meta = META + "MetaTileEntity", tier = IMPL + "MTETieredMachineBlock";
        project(BLOCK, MachineFixture.class.getName().replace('.', '/'),
                "mMetaTileEntity mStoredEnergy mReleaseEnergy mAcceptedAmperes mActiveEUInputs mActiveEUOutputs "
                + "mFacing mAverageEUInput mAverageEUOutput mAverageEUInputIndex mAverageEUOutputIndex",
                "canAcceptEnergyThisTick getFrontFacing isEnergyInputSide isEnergyOutputSide updateActiveEUIOFaces "
                + "updateAvgEUIO ensureAverageEUArrays getAverageElectricInput getAverageElectricOutput");
        project(meta, "java/lang/Object", "mBaseMetaTileEntity",
                "getBaseMetaTileEntity getEUVar isElectric isEnetInput isEnetOutput isInputFacing isOutputFacing "
                + "maxAmperesIn maxEUStore");
        project(tier, meta, "mTier", "");
        project(IMPL + "MTEBasicMachine", tier, "mEUt mMainFacing",
                "isEnetInput isInputFacing maxEUStore maxAmperesIn");
        project(IMPL + "MTEBasicMachineWithRecipe", IMPL + "MTEBasicMachine", "", "");
        project(IMPL + "MTEHatchEnergy", tier, "", "isEnetInput isInputFacing maxEUStore maxAmperesIn");
        project(IMPL + "MTEBasicGenerator", tier, "", "isEnetOutput isOutputFacing");
        project(TURBINE, IMPL + "MTEBasicGenerator", "", "isOutputFacing");
    }
}
