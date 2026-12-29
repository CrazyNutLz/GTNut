import com.Nxer.TwistSpaceTechnology.common.machine.TST_BigBroArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import java.util.UUID;

public class ArrayChecks {
    private static NBTTagCompound save(TST_BigBroArray array) {
        NBTTagCompound tag = new NBTTagCompound();
        array.saveNBTData(tag);
        return tag;
    }
    static void expectOriginalFailure(TST_BigBroArray machine, NBTTagCompound tag) {
        String before = tag.toString();
        try {
            machine.loadNBTData(tag);
            throw new AssertionError("nonempty/invalid data silently discarded");
        } catch (NullPointerException expected) {
            assert expected.getStackTrace()[0].getMethodName().equals("func_77964_b");
            assert machine.ownerUUID == null && before.equals(tag.toString());
        }
    }
    public static void main(String[] args) {
        boolean patched = args[0].equals("patched");
        TST_BigBroArray src = new TST_BigBroArray();
        src.ownerUUID = new UUID(100, 200);
        src.mode = "test";
        src.machineType = "empty";
        src.maxParallelism = (1L << 40);
        NBTTagCompound empty = save(src);
        assert empty.func_150297_b("machines", 10) && empty.func_74775_l("machines").func_82582_d();
        if (!patched) {
            expectOriginalFailure(new TST_BigBroArray(), empty);
        } else {
            for (int i = 0; i < 2; i++) {
                var restored = new TST_BigBroArray();
                String before = empty.toString();
                restored.loadNBTData(empty);
                assert before.equals(empty.toString()) && restored.machines == null && restored.loaded == 1;
                assert src.ownerUUID.equals(restored.ownerUUID);
                assert save(restored).toString().equals(before);
                empty = save(restored);
            }
        }
        var missing = save(src);
        missing.data.remove("machines");
        var absent = new TST_BigBroArray();
        absent.loadNBTData(missing);
        assert src.ownerUUID.equals(absent.ownerUUID) && absent.machines == null;
        for (int kind = 0; kind < 6; kind++) {
            var tag = save(src);
            var target = new TST_BigBroArray();
            switch (kind) {
                case 0 -> tag.func_74775_l("machines").func_74777_a("id", (short) -1);
                case 1 -> tag.func_74775_l("machines").func_74768_a("Count", 1);
                case 2 -> tag.func_74778_a("machines", "");
                case 3 -> tag.func_74782_a("solarTE", new NBTTagCompound());
                case 4 -> target.machines = new ItemStack(Item.VALID);
                case 5 -> target.generatorTE = new TileEntity();
            }
            expectOriginalFailure(target, tag);
        }
        for (int i = 0; i < 512; ++i) {
            src.machines = new ItemStack(Item.VALID);
            src.machines.damage = (short)(i * 557);
            src.machines.field_77994_a = i * 1234;
            if ((i & 1) == 0) {
                src.machines.nbt = new NBTTagCompound();
                src.machines.nbt.func_74772_a("asset", Long.MAX_VALUE - i);
            }
            src.generatorTE = (i & 2) == 0 ? new TileEntity() : null;
            if (src.generatorTE != null) src.generatorTE.charge = Long.MAX_VALUE - i;
            var tag = save(src);
            String before = tag.toString();
            for (int j = 0; j < 2; j++) {
                var copy = new TST_BigBroArray();
                copy.loadNBTData(tag);
                assert copy.loaded == 1 && copy.ownerUUID.equals(src.ownerUUID);
                assert copy.machines.func_77973_b() == Item.VALID;
                assert copy.machines.field_77994_a == i * 1234 && copy.machines.damage == src.machines.damage;
                assert before.equals(tag.toString());
                tag = save(copy);
                assert before.equals(tag.toString());
            }
        }
        System.out.println("PASS " + args[0] + " actual TST methods: empty, absent, 6 guarded cases, 512 double reads");
    }
}
