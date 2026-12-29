package gregtech.api.metatileentity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
public class MetaTileEntity {
    public long pre, post;
    public IGregTechTileEntity machine;
    public void onPreTick(IGregTechTileEntity tile, long timer) { machine = tile; pre += timer; }
    public void onPostTick(IGregTechTileEntity tile, long timer) { machine = tile; post += timer; }
}
