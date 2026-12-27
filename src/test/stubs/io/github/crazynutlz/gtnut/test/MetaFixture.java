package io.github.crazynutlz.gtnut.test;

public class MetaFixture implements gregtech.api.interfaces.metatileentity.IMetaTileEntity {
    public Runnable atChange;
    public void func_70296_d() {
        if (atChange != null) atChange.run();
    }
}
