package gregtech.api.metatileentity;

import gregtech.api.graphs.Node;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.common.covers.Cover;
import net.minecraftforge.common.util.ForgeDirection;

public class BaseMetaPipeEntity extends net.minecraft.tileentity.TileEntity implements IGregTechTileEntity {
    public int fires;
    public gregtech.api.graphs.paths.NodePath path;
    public void setToFire() { fires++; }
    public void reloadLocks() {}
    public void setNodePath(gregtech.api.graphs.paths.NodePath p) { path = p; }
    public Node node;
    public boolean server = true, dead;
    public final Cover cover = new Cover();
    public Node getNode() { return node; }
    public boolean isServerSide() { return server; }
    public boolean isDead() { return dead; }
    public Cover getCoverAtSide(ForgeDirection side) { cover.events ^= side.ordinal(); return cover; }
}
