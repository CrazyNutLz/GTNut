import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

import static org.objectweb.asm.Opcodes.*;

/** Keep the exact original or woven reader in a class with no game bootstrap. */
public class FrequencyChecks extends ClassLoader {
    public static class Input {
        public RandomAccessFile freqMapFile;
        public int[] freqMapOffsets;
        public void loadFreqMap() { throw new AssertionError(); }
    }

    Input project(byte[] code, String name) throws Exception {
        ClassNode node = new ClassNode();
        new ClassReader(code).accept(node, 0);
        node.fields.clear();
        node.superName = "FrequencyChecks$Input";
        node.methods.removeIf(m -> !(m.name.equals("loadFreqMap") || m.name.contains("gtnut$")));
        for (var m : node.methods) if (m.name.equals("loadFreqMap")) m.access = ACC_PUBLIC;
        ClassWriter out = new ClassWriter(0);
        node.accept(new ClassRemapper(out, new SimpleRemapper(node.name, name)));
        MethodVisitor ctor = out.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitMethodInsn(INVOKESPECIAL, node.superName, "<init>", "()V", false);
        ctor.visitInsn(RETURN);
        ctor.visitMaxs(1, 1);
        ctor.visitEnd();
        byte[] result = out.toByteArray();
        return (Input) defineClass(name, result, 0, result.length).getConstructor().newInstance();
    }

    static String read(Input input, Path file, int mode) throws Exception {
        try (var in = mode == 1 ? new RandomAccessFile(file.toFile(), "r") {} :
                new RandomAccessFile(file.toFile(), "r")) {
            input.freqMapFile = in;
            input.freqMapOffsets = null;
            in.seek(123);
            if (mode == 2) in.close();
            String status = "ok";
            try {
                input.loadFreqMap();
            } catch (RuntimeException failure) {
                status = failure.getClass().getName() + "|" + failure.getCause().getClass().getName();
            }
            return status + "/" + (mode == 2 ? -1 : in.getFilePointer());
        }
    }

    static long measure(Input input, Path file) throws Exception {
        int check = 0;
        long start = System.nanoTime();
        for (int i = 0; i < 96; ++i) {
            try (var in = new RandomAccessFile(file.toFile(), "r")) {
                input.freqMapFile = in;
                input.loadFreqMap();
                check += Arrays.hashCode(input.freqMapOffsets);
            }
        }
        result = check;
        return System.nanoTime() - start;
    }
    static volatile int result;

    public static void main(String[] args) throws Exception {
        var loader = new FrequencyChecks();
        String path = "codechicken/wirelessredstone/core/SaveManager.class";
        Input control;
        try (ZipFile jar = new ZipFile(args[0])) {
            control = loader.project(jar.getInputStream(jar.getEntry(path)).readAllBytes(), "Control");
        }
        Input trial = loader.project(Files.readAllBytes(Path.of(path)), "Trial");
        Path file = Path.of("fixture.dat");
        int count = 0;
        for (int page = 0; page < 14; ++page) {
            byte[] a = new byte[10027];
            for (int i = 0; i < 5000; ++i) {
                int v = page * 5000 + i;
                a[2*i] = (byte) (v >>> 8);
                a[2*i+1] = (byte) v;
            }
            for (int n : page != 0 ? new int[]{10000} : new int[]{0, 1, 2, 3, 11, 97, 1023, 8192, 9998, 9999, 10000, 10027}) {
                byte[] raw = Arrays.copyOf(a, n);
                Files.write(file, raw);
                for (int mode = 0; mode < (page == 0 ? 3 : 1); ++mode) {
                    String expected = read(control, file, mode), actual = read(trial, file, mode);
                    assert expected.equals(actual) && Arrays.equals(control.freqMapOffsets, trial.freqMapOffsets);
                    if (mode != 2 && n >= 10000) {
                        assert actual.equals("ok/10000");
                        for (int i = 0; i < 5000; ++i) {
                            int value = (page * 5000 + i) & 65535;
                            assert trial.freqMapOffsets[i] == (value == 65535 ? -1 : value);
                        }
                    } else if (mode != 2) {
                        assert actual.endsWith("EOFException/" + n);
                    }
                    assert Arrays.equals(raw, Files.readAllBytes(file));
                    ++count;
                }
            }
        }
        System.out.println("PASS " + count + " reader pairs, all offsets, truncated and closed files, subclasses and trailing bytes");
        if (Boolean.parseBoolean(args[1])) {
            for (int i = -1; i < 5; ++i) {
                int same = 0;
                for (int side = 0; side < 2; ++side) {
                    int which = (side + i) & 1;
                    long t = measure(which == 0 ? control : trial, file);
                    if (side == 0) same = result;
                    else assert same == result;
                    if (i >= 0) System.out.println("frequency96 " + i + " " + which + " " + t);
                }
            }
        }
    }
}
