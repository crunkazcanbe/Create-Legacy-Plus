package nl.melonstudios.create.tileentity.funnel;

import net.minecraft.util.EnumFacing;

/** a floor (up) or ceiling (down) funnel: the wall funnel's logic with a vertical facing and no belt/depot hand-off */
public class TileEntityFunnelVerticalAdvanced extends TileEntityFunnelWallAdvanced {
    @Override
    public EnumFacing getFacing(int meta) {
        return (meta & 1) != 0 ? EnumFacing.DOWN : EnumFacing.UP;
    }

    @Override
    protected void getDepot() {
        this.depot = null;
    }

    private java.util.Collection<nl.melonstudios.create.util.SubInteractionBox> verticalBoxes;

    /** Create's brass funnel on a floor / under a block: the filter slot sits in the middle of its open face */
    @Override
    public java.util.Collection<nl.melonstudios.create.util.SubInteractionBox> getSubInteractionBoxes() {
        if (this.verticalBoxes == null) {
            float size = 0.25F, h = size / 2;
            boolean up = this.getFacing(this.getBlockMetadata()) == EnumFacing.UP;
            this.verticalBoxes = java.util.Collections.singleton(new nl.melonstudios.create.util.SubInteractionBox(
                    0.5F - h, (up ? 10.5F / 16 : 5.5F / 16) - h, 0.5F - h, size, new FunnelInteraction(this)));
        }
        return this.verticalBoxes;
    }

    @Override
    public void updateContainingBlockInfo() {
        super.updateContainingBlockInfo();
        this.verticalBoxes = null;
    }
}
