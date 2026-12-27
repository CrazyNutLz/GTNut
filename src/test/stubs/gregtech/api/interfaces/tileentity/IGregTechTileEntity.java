package gregtech.api.interfaces.tileentity;

import net.minecraftforge.common.util.ForgeDirection;
import gregtech.common.covers.Cover;

public interface IGregTechTileEntity {
    boolean isServerSide();
    boolean isDead();
    default ForgeDirection getFrontFacing() { return ForgeDirection.UNKNOWN; }
    Cover getCoverAtSide(ForgeDirection side);
}
