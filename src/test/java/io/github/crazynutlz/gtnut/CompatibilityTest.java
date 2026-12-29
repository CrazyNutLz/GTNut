package io.github.crazynutlz.gtnut;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;

public final class CompatibilityTest {
    public static void main(String[] args) throws Exception {
        String gt = Compatibility.digest(new File(args[0]));
        String uni = Compatibility.digest(Compatibility.archiveOf(ILateMixinLoader.class));
        if (!Compatibility.GT.equals(gt) || !Compatibility.UNI.equals(uni)) throw new AssertionError();
        Properties p = new Properties();
        assert Compatibility.select(true, gt, uni, p).equals(Arrays.asList(
                "CableMixin", "DemandMixin", "MachineSlotsMixin", "RecipeBackendMixin", "RecipeQueryMixin",
                "IngredientMixin", "LookupBranchMixin", "LookupFrameMixin", "LookupIteratorMixin"));
        var empty = Collections.<String>emptyList();
        var extensions = Arrays.asList("TeslaRegistrationMixin", "CompactMixin", "RecipeStreamMixin");
        assert Compatibility.extensions(empty, gt, uni, p).equals(extensions);
        assert Compatibility.extensions(empty, gt + "0", uni, p).isEmpty();
        assert Compatibility.extensions(empty, gt, uni + "0", p).isEmpty();
        Path guards = Files.createTempDirectory("tesla-switch");
        assert !Compatibility.supportsFrequency(gt, uni, Compatibility.WR, p);
        Properties rings = new Properties();
        rings.setProperty("gtnut.emptyHistory", "true");
        assert Compatibility.extensions(empty, gt, uni, rings).contains("EmptyHistoryMixin");
        assert Compatibility.extensions(empty, gt + "0", uni, rings).isEmpty();
        assert Compatibility.extensions(empty, gt, uni + "0", rings).isEmpty();
        Path noHistory = Files.createFile(guards.resolve("gtnut-disable-empty-history.flag"));
        assert Compatibility.extensions(empty, gt, uni, Compatibility.switches(guards.toFile(), rings)).equals(extensions);
        Files.delete(noHistory);
        rings.setProperty("gtnut.enabled", "false");
        assert Compatibility.extensions(empty, gt, uni, rings).isEmpty();
        Properties wr = new Properties();
        wr.setProperty("gtnut.frequency", "true");
        assert Compatibility.supportsFrequency(gt, uni, Compatibility.WR, wr);
        assert !Compatibility.supportsFrequency(gt, uni, "", wr);
        assert !Compatibility.supportsFrequency(gt, uni, Compatibility.WR + "0", wr);
        assert !Compatibility.supportsFrequency(gt + "0", uni, Compatibility.WR, wr);
        assert !Compatibility.supportsFrequency(gt, uni + "0", Compatibility.WR, wr);
        Path wrFlag = Files.createFile(guards.resolve("gtnut-disable-frequency.flag"));
        assert !Compatibility.supportsFrequency(gt, uni, Compatibility.WR, Compatibility.switches(guards.toFile(), wr));
        Files.delete(wrFlag);
        Properties oc = new Properties();
        assert !Compatibility.supportsOcSweep(gt, uni, Compatibility.OC, oc);
        oc.setProperty("gtnut.ocSweep", "true");
        assert Compatibility.supportsOcSweep(gt, uni, Compatibility.OC, oc) == OcSweep.available();
        assert !Compatibility.supportsOcSweep(gt, uni, "", oc);
        assert !Compatibility.supportsOcSweep(gt, uni, Compatibility.OC + "x", oc);
        assert !Compatibility.supportsOcSweep(gt, uni + "x", Compatibility.OC, oc);
        assert !Compatibility.supportsOcSweep(gt + "x", uni, Compatibility.OC, oc);
        Path ocFlag = Files.createFile(guards.resolve("gtnut-disable-oc-sweep.flag"));
        assert !Compatibility.supportsOcSweep(gt, uni, Compatibility.OC, Compatibility.switches(guards.toFile(), oc));
        Files.delete(ocFlag);
        oc.setProperty("gtnut.enabled", "false");
        assert !Compatibility.supportsOcSweep(gt, uni, Compatibility.OC, oc);
        wr.setProperty("gtnut.enabled", "false");
        assert !Compatibility.supportsFrequency(gt, uni, Compatibility.WR, wr);
        for (String name : Arrays.asList("recipes", "streams")) {
            Path file = Files.createFile(guards.resolve("gtnut-disable-" + name + ".flag"));
            var off = Compatibility.switches(guards.toFile(), p);
            assert Compatibility.extensions(empty, gt, uni, off).equals(extensions.subList(0, 2));
            assert Compatibility.select(true, gt, uni, off).contains("RecipeQueryMixin") == name.equals("streams");
            Files.delete(file);
        }
        Files.createFile(guards.resolve("gtnut-disable-tesla.flag"));
        var settings = Compatibility.switches(guards.toFile(), p);
        assert Compatibility.extensions(empty, gt, uni, settings).equals(extensions.subList(1, 3));
        Files.createFile(guards.resolve("gtnut-disable-compact.flag"));
        assert Compatibility.extensions(empty, gt, uni, Compatibility.switches(guards.toFile(), p)).equals(extensions.subList(2, 3));
        Files.delete(guards.resolve("gtnut-disable-compact.flag"));
        assert Compatibility.select(true, gt, uni, settings).size() == 9;
        Files.delete(guards.resolve("gtnut-disable-tesla.flag"));
        assert Compatibility.supportsArray(gt, uni, Compatibility.TST, p);
        assert !Compatibility.supportsArray(gt, uni, "", p);
        assert !Compatibility.supportsArray(gt, uni, Compatibility.TST + "0", p);
        assert !Compatibility.supportsArray(gt + "0", uni, Compatibility.TST, p);
        assert !Compatibility.supportsArray(gt, uni + "0", Compatibility.TST, p);
        Files.createFile(guards.resolve("gtnut-disable-array.flag"));
        var noArray = Compatibility.switches(guards.toFile(), p);
        assert !Compatibility.supportsArray(gt, uni, Compatibility.TST, noArray);
        assert Compatibility.extensions(empty, gt, uni, noArray).equals(extensions);
        Files.delete(guards.resolve("gtnut-disable-array.flag"));
        Files.delete(guards);
        String java = System.getProperty("java.specification.version");
        try {
            System.setProperty("java.specification.version", "17");
            assert Compatibility.extensions(empty, gt, uni, p).isEmpty();
            assert Collections.disjoint(Compatibility.select(true, gt, uni, p),
                    Arrays.asList("RecipeBackendMixin", "RecipeQueryMixin"));
        } finally {
            System.setProperty("java.specification.version", java);
        }
        assert Compatibility.select(false, gt, uni, p).isEmpty();
        assert Compatibility.select(true, gt.substring(1), uni, p).isEmpty();
        assert Compatibility.select(true, gt, uni + "0", p).isEmpty();
        assert Compatibility.select(true, null, null, p).isEmpty();
        assert Compatibility.digest(null).isEmpty();
        assert Compatibility.digest(new File("not-an-input.jar")).isEmpty();
        for (String other : new String[]{"false", "True", "1", "true ", ""}) {
            p.setProperty("gtnut.enabled", other);
            assert Compatibility.extensions(empty, gt, uni, p).isEmpty();
            assert Compatibility.select(true, gt, uni, p).isEmpty();
        }
        p.clear();
        p.setProperty("gtnut.recipes", "false");
        p.setProperty("gtnut.order", "false");
        p.setProperty("gtnut.slots", "false");
        p.setProperty("gtnut.demand", "false");
        assert Compatibility.select(true, gt, uni, p).equals(Collections.singletonList("CableMixin"));
        p.setProperty("gtnut.power", "false");
        assert Compatibility.select(true, gt, uni, p).isEmpty();
        p.setProperty("gtnut.slots", "true");
        assert Compatibility.select(true, gt, uni, p).equals(Collections.singletonList("MachineSlotsMixin"));
        for (int k = 0; k < 4; ++k) {
            Properties trial = new Properties();
            trial.setProperty("gtnut.recipes", Boolean.toString((k & 1) != 0));
            trial.setProperty("gtnut.order", Boolean.toString((k & 2) != 0));
            var candidates = Compatibility.select(true, gt, uni, trial);
            for (String name : Arrays.asList("RecipeBackendMixin", "RecipeQueryMixin"))
                assert candidates.contains(name) == ((k & 1) != 0);
            for (String name : Arrays.asList("IngredientMixin", "LookupBranchMixin", "LookupFrameMixin",
                    "LookupIteratorMixin")) assert candidates.contains(name) == ((k & 2) != 0);
            assert Compatibility.select(true, "different", uni, trial).isEmpty();
            assert Compatibility.select(true, gt, "", trial).isEmpty();
            assert Compatibility.select(false, gt, uni, trial).isEmpty();
            trial.setProperty("gtnut.enabled", "false");
            assert Compatibility.select(true, gt, uni, trial).isEmpty();
        }
        Path dir = Files.createTempDirectory(Path.of("."), "flags");
        p.clear();
        assert Compatibility.select(true, gt, uni, Compatibility.switches(null, p)).isEmpty();
        assert Compatibility.select(true, gt, uni, Compatibility.switches(dir.resolve("missing").toFile(), p)).isEmpty();
        for (int mask = 0; mask < 64; mask++) {
            Path[] flags = {dir.resolve("gtnut-disable.flag"), dir.resolve("gtnut-disable-power.flag"),
                    dir.resolve("gtnut-disable-slots.flag"), dir.resolve("gtnut-disable-demand.flag"),
                    dir.resolve("gtnut-disable-recipes.flag"), dir.resolve("gtnut-disable-order.flag")};
            for (int i = 0; i < flags.length; i++) {
                if ((mask & (1 << i)) != 0) Files.createFile(flags[i]);
            }
            for (int disabled = 0; disabled < 64; disabled++) {
                Properties input = new Properties(), expected = new Properties();
                String[] keys = {"gtnut.enabled", "gtnut.power", "gtnut.slots", "gtnut.demand",
                        "gtnut.recipes", "gtnut.order"};
                for (int i = 0; i < keys.length; ++i) {
                    input.setProperty(keys[i], Boolean.toString((disabled & (1 << i)) == 0));
                    expected.setProperty(keys[i], Boolean.toString(((mask | disabled) & (1 << i)) == 0));
                }
                Object original = input.clone();
                assert Compatibility.select(true, gt, uni, Compatibility.switches(dir.toFile(), input))
                        .equals(Compatibility.select(true, gt, uni, expected));
                var selected = Compatibility.select(true, gt, uni, expected);
                int denied = mask | disabled;
                assert selected.contains("DemandMixin") == ((denied & 11) == 0);
                assert selected.contains("CableMixin") == ((denied & 3) == 0);
                assert selected.contains("MachineSlotsMixin") == ((denied & 5) == 0);
                assert selected.contains("RecipeBackendMixin") == ((denied & 17) == 0);
                assert selected.contains("RecipeQueryMixin") == ((denied & 17) == 0);
                for (String name : Arrays.asList("IngredientMixin", "LookupBranchMixin", "LookupFrameMixin",
                        "LookupIteratorMixin")) assert selected.contains(name) == ((denied & 33) == 0);
                assert input.equals(original);
            }
            for (Path flag : flags) Files.deleteIfExists(flag);
        }
        Files.delete(dir);
        for (int mask = 0; mask < 256; ++mask) {
            SlotBuffer buffer = new SlotBuffer(8);
            int[] expected = new int[Integer.bitCount(mask)];
            for (int slot = 0, i = 0; slot < 8; slot++) {
                if ((mask & (1 << slot)) != 0) {
                    buffer.add(slot);
                    expected[i++] = slot;
                }
            }
            int[] a = buffer.toArray();
            assert Arrays.equals(expected, a);
            Arrays.fill(a, -1);
            int[] another = buffer.toArray();
            assert a != another && Arrays.equals(expected, another);
        }
        for (int[] sequence : new int[][]{{0, 0}, {9, 4, 0}, {-1, 0, 3}, {4, 64, 6, 128, -1},
                {0, 1, 2, 4, 26, 63, 64, 65}, {Integer.MIN_VALUE, Integer.MAX_VALUE}}) {
            SlotBuffer buffer = new SlotBuffer(sequence.length / 2);
            for (int value : sequence) buffer.add(value);
            assert Arrays.equals(sequence, buffer.toArray());
            assert buffer.toArray() != buffer.toArray();
        }
        System.out.println("PASS exact identities, version and side guards, 4096 marker/property combinations, 256 small layouts, slot spill");
    }
}
