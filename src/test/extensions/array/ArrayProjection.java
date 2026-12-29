import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import java.util.Set;

/** Keep the actual methods, including the transformed call site and handler.
 * The isolated type supplies a no-arg constructor, fields and inert parent. */
public class ArrayProjection {
    public static void main(String[] args) throws Exception {
        var shell = Projection.load(Files.readAllBytes(Path.of("shell.bin")));
        try (var z = new ZipFile(args[0])) {
            byte[] input = args[1].equals("control")
                    ? z.getInputStream(z.getEntry(shell.name + ".class")).readAllBytes()
                    : Files.readAllBytes(Path.of("woven.bin"));
            var def = Projection.load(input);
            if (!def.name.equals(shell.name) || !def.superName.equals(shell.superName)) throw new AssertionError();
            var methods = Set.of("loadNBTData", "saveNBTData");
            var actual = def.methods.stream()
                    .filter(m -> methods.contains(m.name) || m.name.contains("gtnut$hasMachine")).toList();
            if (actual.size() != (args[1].equals("control") ? 2 : 3)) throw new AssertionError("projection");
            shell.methods.addAll(actual);
            Projection.write(shell);
        }
    }
}
