package io.github.crazynutlz.gtnut.test;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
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

    private static void make(ZipFile jar, Path dest, String overlay, String name, String method) throws Exception {
        String binary = name.replace('.', '/'), path = binary + ".class";
        String selected = jar.getEntry(overlay + path) != null ? overlay + path : path;
        ClassNode src = new ClassNode();
        new ClassReader(jar.getInputStream(jar.getEntry(selected))).accept(src, 0);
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
                fn.accept(out);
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
            make(jar, dest, overlay, CABLE, "transferElectricity");
            make(jar, dest, overlay, MACHINE, "func_94128_d");
        }
    }
}
