package nl.melonstudios.create.tileentity.train;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Just here so the curve gets a renderer that can draw outside its own block. */
public class TileEntityTrackCurve extends TileEntity {
    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(5); }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() { return 160 * 160; }
}
