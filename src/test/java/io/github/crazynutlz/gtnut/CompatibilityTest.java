package io.github.crazynutlz.gtnut;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;

public final class CompatibilityTest {
    public static void main(String[] args) throws Exception {
        String gt = Compatibility.digest(new File(args[0]));
        String uni = Compatibility.digest(Compatibility.archiveOf(ILateMixinLoader.class));
        if (!Compatibility.GT.equals(gt) || !Compatibility.UNI.equals(uni)) throw new AssertionError();
        Properties p = new Properties();
        assert Compatibility.select(true, gt, uni, p).equals(Arrays.asList("CableMixin", "MachineSlotsMixin"));
        assert Compatibility.select(false, gt, uni, p).isEmpty();
        assert Compatibility.select(true, gt.substring(1), uni, p).isEmpty();
        assert Compatibility.select(true, gt, uni + "0", p).isEmpty();
        assert Compatibility.select(true, null, null, p).isEmpty();
        assert Compatibility.digest(null).isEmpty();
        assert Compatibility.digest(new File("not-an-input.jar")).isEmpty();
        for (String other : new String[]{"false", "True", "1", "true ", ""}) {
            p.setProperty("gtnut.enabled", other);
            assert Compatibility.select(true, gt, uni, p).isEmpty();
        }
        p.clear();
        p.setProperty("gtnut.slots", "false");
        assert Compatibility.select(true, gt, uni, p).equals(Collections.singletonList("CableMixin"));
        p.setProperty("gtnut.power", "false");
        assert Compatibility.select(true, gt, uni, p).isEmpty();
        p.setProperty("gtnut.slots", "true");
        assert Compatibility.select(true, gt, uni, p).equals(Collections.singletonList("MachineSlotsMixin"));
        System.out.println("PASS target, loader and side guard, unknown versions and switches");
    }
}
