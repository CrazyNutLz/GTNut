package io.github.crazynutlz.gtnut.test;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.LocalVariablesSorter;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.zip.ZipFile;

/** Only for an isolated test classpath. Do not ship generated fixture classes. */
public final class Projection {
    static final String CABLE = "gregtech.api.metatileentity.implementations.MTECable";
    static final String MACHINE = "gregtech.api.metatileentity.CommonMetaTileEntity";

    private static void make(ZipFile jar, Path dest, String overlay, String name, String method, boolean reorder) throws Exception {
        String binary = name.replace('.', '/'), path = binary + ".class";
        String selected = jar.getEntry(overlay + path) != null ? overlay + path : path;
        ClassNode src = new ClassNode();
        new ClassReader(jar.getInputStream(jar.getEntry(selected))).accept(src, reorder ? ClassReader.EXPAND_FRAMES : 0);
        String base = Fixture.class.getName().replace('.', '/');
        ClassWriter out = new ClassWriter(0);
        out.visit(src.version, Opcodes.ACC_PUBLIC, binary, null, base, null);
        var init = out.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, base, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        int seen = 0;
        for (MethodNode fn : src.methods) {
            if (fn.name.equals(method)) {
                if (reorder) {
                    // Reproduce the FML remap: the earlier ASTORE of the temporary Node
                    // precedes the stored PowerNode and changes their local variable order.
                    MethodNode sorted = new MethodNode(fn.access, fn.name, fn.desc, fn.signature, null);
                    fn.accept(new LocalVariablesSorter(fn.access, fn.desc, sorted));
                    if (name.equals(CABLE)) {
                        java.util.List<Integer> variables = new java.util.ArrayList<>();
                        for (var insn : sorted.instructions) {
                            if (insn.getOpcode() == Opcodes.ASTORE) variables.add(((VarInsnNode) insn).var);
                        }
                        if (!variables.subList(0, 3).equals(java.util.Arrays.asList(7, 8, 9))) {
                            throw new AssertionError("unexpected remap " + variables);
                        }
                    }
                    sorted.accept(out);
                } else {
                    fn.accept(out);
                }
                fn.name = "original";
                fn.accept(out);
                seen++;
            }
        }
        if (seen != 1) throw new AssertionError(method);
        out.visitEnd();
        Path pathOut = dest.resolve(path);
        Files.createDirectories(pathOut.getParent());
        Files.write(pathOut, out.toByteArray());
        System.out.println("fixture " + selected);
    }

    public static void main(String[] args) throws Exception {
        try (ZipFile jar = new ZipFile(args[0])) {
            Path dest = Paths.get(args[1]);
            String overlay = args[2].equals("base") ? "" : "META-INF/versions/17/";
            boolean reorder = args[3].equals("sorted");
            System.out.println("layout " + args[3]);
            make(jar, dest, overlay, CABLE, "transferElectricity", reorder);
            make(jar, dest, overlay, MACHINE, "func_94128_d", reorder);
        }
    }
}
