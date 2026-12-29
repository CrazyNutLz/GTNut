import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;

/** Apply the pack's actual transformer to a test-only copy of each target. */
public final class WeaveExtensions {
    public static void main(String[] args) throws Exception {
        Path base = Path.of(args[0]);
        URL[] urls = new URL[args.length];
        for (int i = 0; i < args.length; ++i) urls[i] = Path.of(args[i]).toUri().toURL();
        Launch.blackboard = new HashMap<>();
        Launch.classLoader = new LaunchClassLoader(urls);
        Thread.currentThread().setContextClassLoader(Launch.classLoader);
        MixinBootstrap.init();
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        MixinEnvironment env = MixinEnvironment.getDefaultEnvironment();
        env.setSide(MixinEnvironment.Side.SERVER);
        Mixins.addConfiguration("mixins.extensions.json");
        var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        phase.setAccessible(true);
        phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
        IMixinTransformer tx = (IMixinTransformer) env.getActiveTransformer();
        for (String name : Files.readAllLines(base.resolve("targets"))) {
            Path file = base.resolve(name.replace('.', '/') + ".class");
            byte[] before = Files.readAllBytes(file);
            byte[] after = tx.transformClassBytes(name, name, before);
            if (after == null || Arrays.equals(before, after)) throw new AssertionError(name);
            Files.write(file, after);
            System.out.println("woven " + name);
        }
    }
}
