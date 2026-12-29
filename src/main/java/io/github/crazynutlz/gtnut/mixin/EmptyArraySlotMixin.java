package io.github.crazynutlz.gtnut.mixin;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** TST 0.8.3 writes an empty compound for an unoccupied machine slot.
 * Let the normal absent-slot branch run, including the trailing owner read.
 * Never infer an item from damage, catch a load failure or rewrite the tag. */
@Mixin(targets = "com.Nxer.TwistSpaceTechnology.common.machine.TST_BigBroArray", remap = false)
public abstract class EmptyArraySlotMixin {
    @Shadow private ItemStack machines;
    @Shadow private TileEntity generatorTE;

    @Redirect(method = "loadNBTData(Lnet/minecraft/nbt/NBTTagCompound;)V",
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/nbt/NBTTagCompound;func_74764_b(Ljava/lang/String;)Z"),
            require = 1, allow = 1, remap = false)
    private boolean gtnut$hasMachine(NBTTagCompound tag, String key) {
        if (!tag.func_74764_b(key)) return false;
        if (!"machines".equals(key) || machines != null || generatorTE != null
                || tag.func_74764_b("solarTE") || !tag.func_150297_b(key, 10)) return true;
        return !tag.func_74775_l(key).func_82582_d();
    }
}
