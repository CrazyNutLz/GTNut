package io.github.crazynutlz.gtnut.test;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.LocalVariablesSorter;
import org.objectweb.asm.tree.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipFile;

/** Original find/findAll, match pipeline, voltage, cache, input filter and stream utilities.
 * Only lookup source, recipe internals and game data are supplied by the test. */
final class RecipeProjection implements Opcodes {
    static final String PACK = "gregtech/api/recipe/";
    static final String BACKEND = PACK + "RecipeMapBackend";
    static final String QUERY = PACK + "FindRecipeQuery";

    private static void delegate(ClassWriter out, String base, MethodNode m) {
        var impl = out.visitMethod(ACC_PUBLIC, m.name, m.desc, null, null);
        impl.visitCode();
        impl.visitVarInsn(ALOAD, 0);
        impl.visitVarInsn(ALOAD, 1);
        impl.visitVarInsn(ALOAD, 2);
        impl.visitMethodInsn(INVOKESPECIAL, base, m.name, m.desc, false);
        impl.visitInsn(m.name.equals("hash") ? IRETURN : ARETURN);
        impl.visitMaxs(3, 3);
        impl.visitEnd();
    }

    static void make(ZipFile jar, Path dest, String overlay, boolean sorted) throws Exception {
        for (String name : List.of("GTRecipeLookup", "GTRecipeLookup$Node", "GTRecipeLookup$RecipeIterator",
                "GTRecipeLookup$SearchFrame", "GTRecipeLookupBranch", "GTRecipeLookupIngredient",
                "GTItemStackLookupIngredient", "GTItemDataLookupIngredient", "GTOreDictLookupIngredient",
                "GTFluidLookupIngredient")) {
            String file = PACK + "lookup/" + name + ".class";
            var entry = jar.getEntry(overlay + file);
            if (entry == null) entry = jar.getEntry(file);
            Files.createDirectories(dest.resolve(file).getParent());
            try (var src = jar.getInputStream(entry)) {
                Files.copy(src, dest.resolve(file));
            }
        }
        for (String path : List.of(BACKEND, QUERY, "gregtech/api/util/GTStreamUtil")) {
            String file = path + ".class";
            var entry = jar.getEntry(overlay + file);
            if (entry == null) entry = jar.getEntry(file);
            ClassNode node = new ClassNode();
            new ClassReader(jar.getInputStream(entry)).accept(node, ClassReader.EXPAND_FRAMES);
            ClassWriter out = new ClassWriter(0);
            boolean backend = path.equals(BACKEND);
            String parent = backend ? PACK + "Candidates" : "java/lang/Object";
            out.visit(node.version, ACC_PUBLIC, path, null, parent, null);
            for (var f : node.fields) {
                if (backend && !Set.of("recipesByCategory", "cacheMap", "properties", "recipeLookup").contains(f.name)) continue;
                if (backend) {
                    f.access = (f.access & ACC_FINAL) | ACC_PUBLIC;
                    f.signature = null;
                }
                f.accept(out);
            }
            if (backend) {
                var init = out.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
                init.visitCode();
                init.visitVarInsn(ALOAD, 0);
                init.visitMethodInsn(INVOKESPECIAL, parent, "<init>", "()V", false);
                for (String type : List.of("java/util/HashMap", PACK + "RecipeMapBackendProperties")) {
                    boolean map = type.endsWith("HashMap");
                    init.visitVarInsn(ALOAD, 0);
                    init.visitTypeInsn(NEW, type);
                    init.visitInsn(DUP);
                    init.visitMethodInsn(INVOKESPECIAL, type, "<init>", "()V", false);
                    init.visitFieldInsn(PUTFIELD, path, map ? "recipesByCategory" : "properties",
                            map ? "Ljava/util/Map;" : "L" + type + ";");
                }
                init.visitVarInsn(ALOAD, 0);
                init.visitIntInsn(SIPUSH, 256);
                init.visitTypeInsn(ANEWARRAY, "gregtech/api/util/GTRecipe");
                init.visitFieldInsn(PUTFIELD, path, "cacheMap", "[Lgregtech/api/util/GTRecipe;");
                init.visitInsn(RETURN);
                init.visitMaxs(3, 1);
                init.visitEnd();
            }
            for (var m : node.methods) {
                if (backend) {
                    if (m.name.equals("hash")) {
                        delegate(out, parent, m);
                        continue;
                    }
                    if (m.name.equals("lookupCandidateStream")) {
                        // Keep the real lookup in place. Tests for the outer stream may
                        // instead use an instrumented candidate sequence.
                        InsnList enter = new InsnList();
                        LabelNode normal = new LabelNode();
                        enter.add(new VarInsnNode(ALOAD, 0));
                        enter.add(new FieldInsnNode(GETFIELD, path, "recipeLookup",
                                "Lgregtech/api/recipe/lookup/GTRecipeLookup;"));
                        enter.add(new JumpInsnNode(IFNONNULL, normal));
                        for (int i = 0; i < 3; i++) enter.add(new VarInsnNode(ALOAD, i));
                        enter.add(new MethodInsnNode(INVOKESPECIAL, parent, m.name, m.desc, false));
                        enter.add(new InsnNode(ARETURN));
                        enter.add(normal);
                        enter.add(new FrameNode(F_NEW, 3, new Object[]{path, "[Lnet/minecraft/item/ItemStack;",
                                "[Lnet/minecraftforge/fluids/FluidStack;"}, 0, new Object[0]));
                        m.instructions.insert(enter);
                        // The test-only null-tree delegate pushes this plus both arrays.
                        // Disabled modes do not run the Mixin writer that recomputes maxima.
                        m.maxStack = Math.max(m.maxStack, 3);
                        m.access = ACC_PUBLIC;
                    }
                    if (!m.name.startsWith("lambda$matchRecipeStream")
                            && !m.name.startsWith("lambda$lookupCandidateStream")
                            && !m.name.equals("lookupCandidateStream") && !m.name.equals("addLookupIngredient") &&
                            !Set.of("matchRecipeStream", "filterFindRecipe", "modifyFoundRecipe", "cache",
                                    "doesOverwriteFindRecipe", "overwriteFindRecipe", "findFallback").contains(m.name))
                        continue;
                }
                if (path.equals(QUERY) && m.name.equals("<init>")) m.access = ACC_PUBLIC;
                if (sorted) {
                    var copy = new MethodNode(m.access, m.name, m.desc, m.signature, null);
                    m.accept(new LocalVariablesSorter(m.access, m.desc, copy));
                    copy.accept(out);
                } else m.accept(out);
                if (backend && m.name.equals("lookupCandidateStream")) {
                    m.name = "originalLookup";
                    m.accept(out);
                }
                if (backend && m.name.equals("matchRecipeStream")) {
                    m.name = "originalMatch";
                    m.accept(out);
                }
                if (path.equals(QUERY) && (m.name.equals("find") || m.name.equals("findAll"))) {
                    boolean first = m.name.equals("find");
                    m.name = first ? "originalFind" : "originalFindAll";
                    int edits = 0;
                    for (var insn : m.instructions) {
                        if (insn instanceof MethodInsnNode call
                                && call.owner.equals(first ? QUERY : BACKEND)
                                && call.name.equals(first ? "findAll" : "matchRecipeStream")) {
                            call.name = first ? "originalFindAll" : "originalMatch";
                            ++edits;
                        }
                    }
                    if (edits != 1) throw new AssertionError("incomplete recipe control");
                    m.accept(out);
                }
            }
            out.visitEnd();
            Files.createDirectories(dest.resolve(file).getParent());
            Files.write(dest.resolve(file), out.toByteArray());
        }
    }
}
