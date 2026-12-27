package io.github.crazynutlz.gtnut.test;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;

/** Run the actual bundled Mixin transformer without loading Minecraft or initializing GT. */
public final class Weave {
    public static void main(String[] args) throws Exception {
        Path fixtures = Paths.get(args[0]);
        URL[] urls = new URL[args.length];
        for (int i = 0; i < args.length; ++i) urls[i] = Paths.get(args[i]).toUri().toURL();
        Launch.blackboard = new HashMap<>();
        Launch.classLoader = new LaunchClassLoader(urls);
        Thread.currentThread().setContextClassLoader(Launch.classLoader);
        MixinBootstrap.init();
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        MixinEnvironment env = MixinEnvironment.getDefaultEnvironment();
        env.setSide(MixinEnvironment.Side.SERVER);
        Mixins.addConfiguration("mixins.gtnut.test.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        IMixinTransformer tx = (IMixinTransformer) env.getActiveTransformer();
        for (String name : new String[] { Projection.CABLE, Projection.MACHINE, MachineProjection.BLOCK.replace('/', '.'),
                "gregtech.api.metatileentity.MetaTileEntity", "gregtech.api.graphs.consumers.NodeGTBaseMetaTile" }) {
            Path file = fixtures.resolve(name.replace('.', '/') + ".class");
            byte[] before = Files.readAllBytes(file);
            byte[] after = tx.transformClassBytes(name, name, before);
            String mode = System.getProperty("trial.mode", "both");
            boolean extra = name.equals("gregtech.api.metatileentity.MetaTileEntity")
                    || name.endsWith(".NodeGTBaseMetaTile");
            boolean expected = extra ? mode.equals("grid") : mode.equals("both") ||
                    (name.equals(Projection.MACHINE) ? mode.equals("slots")
                            : mode.equals("power") || mode.equals("grid") ||
                                    !name.equals(Projection.CABLE) && mode.equals("faces"));
            if (expected == (after == null || Arrays.equals(before, after)))
                throw new AssertionError("unexpected transformation in mode " + mode + ": " + name);
            if (expected) Files.write(file, after);
            System.out.println((expected ? "woven " : "unchanged ") + name + " mode=" + mode);
        }
    }
}
