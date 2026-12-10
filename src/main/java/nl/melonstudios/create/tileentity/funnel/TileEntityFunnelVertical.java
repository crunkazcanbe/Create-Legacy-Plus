package nl.melonstudios.create.tileentity.funnel;

import net.minecraft.util.EnumFacing;

/** a floor (up) or ceiling (down) funnel: the wall funnel's logic with a vertical facing and no belt/depot hand-off */
public class TileEntityFunnelVertical extends TileEntityFunnelWall {
    @Override
    public EnumFacing getFacing(int meta) {
        return (meta & 1) != 0 ? EnumFacing.DOWN : EnumFacing.UP;
    }

    @Override
    protected void getDepot() {
        this.depot = null;
    }
}
