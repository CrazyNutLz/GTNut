package gregtech.api.interfaces.tileentity;
import net.minecraft.world.World;
public interface IGregTechTileEntity {
    default World getWorld() { return null; }
    default int getXCoord() { return 0; }
    default short getYCoord() { return 0; }
    default int getZCoord() { return 0; }
    default boolean isClientSide() { return false; }
}
