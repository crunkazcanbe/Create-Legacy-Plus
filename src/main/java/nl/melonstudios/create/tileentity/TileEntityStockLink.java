package nl.melonstudios.create.tileentity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import nl.melonstudios.create.block.BlockStockLink;
import nl.melonstudios.create.logistics.StockNetworks;

import javax.annotation.Nullable;

/** Stock Link: puts the Packager it sits on (and the chest behind that) into a stock network. */
public class TileEntityStockLink extends TileEntity implements ITickable {
    public String network() { return StockNetworks.signText(this.world, this.pos, "main"); }

    @Nullable
    public TileEntityPackager packager() {
        EnumFacing f = this.world.getBlockState(this.pos).getValue(BlockStockLink.FACING);
        TileEntity te = this.world.getTileEntity(this.pos.offset(f.getOpposite()));
        return te instanceof TileEntityPackager ? (TileEntityPackager) te : null;
    }

    @Override
    public void update() {
        if (!this.world.isRemote && this.world.getTotalWorldTime() % 20 == 0) StockNetworks.join(this.world, this.network(), this.pos);
    }
}
