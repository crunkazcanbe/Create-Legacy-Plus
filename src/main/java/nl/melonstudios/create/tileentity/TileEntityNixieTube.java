package nl.melonstudios.create.tileentity;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.init.BlockInit;

import javax.annotation.Nullable;

public class TileEntityNixieTube extends TileEntity {
    @Nullable public String text;      // 2 chars of a custom message, or null = show the redstone signal
    public int color;                  // 0 = Create's orange, 1..16 = dye colour + 1 (Create 6 dyed nixie tubes)

    /** the direction the row continues in (reading order) */
    public static EnumFacing along(IBlockState s) { return s.getValue(BlockHorizontal.FACING); }   // both tubes sit along FACING

    private static boolean sameRow(World w, BlockPos p, IBlockState s) {
        IBlockState o = w.getBlockState(p);
        return o.getBlock() == BlockInit.NIXIE_TUBE && o.getValue(BlockHorizontal.FACING) == s.getValue(BlockHorizontal.FACING);
    }

    /** write a message across the row this tube belongs to (2 letters per tube), or clear it */
    public static void writeRow(World w, BlockPos pos, @Nullable String msg) {
        IBlockState s = w.getBlockState(pos);
        EnumFacing dir = along(s);
        BlockPos p = pos;
        for (int i = 0; i < 64 && sameRow(w, p.offset(dir.getOpposite()), s); i++) p = p.offset(dir.getOpposite());
        int i = 0;
        for (; i < 64 && sameRow(w, p, s); i++, p = p.offset(dir)) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof TileEntityNixieTube)) continue;
            String part = null;
            if (msg != null) { int a = Math.min(msg.length(), i * 2); part = (msg + "  ").substring(a, a + 2); }
            ((TileEntityNixieTube) te).text = part;
            te.markDirty();
            w.notifyBlockUpdate(p, s, s, 3);
        }
    }

    /** dye the whole row (Create: dyeing a nixie tube recolours the row it is part of) */
    public static void dyeRow(World w, BlockPos pos, int color) {
        IBlockState s = w.getBlockState(pos);
        EnumFacing dir = along(s);
        BlockPos p = pos;
        for (int i = 0; i < 64 && sameRow(w, p.offset(dir.getOpposite()), s); i++) p = p.offset(dir.getOpposite());
        for (int i = 0; i < 64 && sameRow(w, p, s); i++, p = p.offset(dir)) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof TileEntityNixieTube)) continue;
            ((TileEntityNixieTube) te).color = color;
            te.markDirty();
            w.notifyBlockUpdate(p, s, s, 3);
        }
    }

    /** what the two tubes show */
    public String[] shown() {
        if (this.text != null) return new String[]{this.text.substring(0, 1), this.text.substring(1, 2)};
        int power = this.world.isBlockIndirectlyGettingPowered(this.pos);
        String s = power < 10 ? " " + power : String.valueOf(power);
        return new String[]{s.substring(0, 1), s.substring(1, 2)};
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); if (this.text != null) nbt.setString("Text", this.text); if (this.color != 0) nbt.setInteger("Color", this.color); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        String t = nbt.hasKey("Text") ? nbt.getString("Text") : null;
        this.text = t == null ? null : (t + "  ").substring(0, 2);
        this.color = nbt.getInteger("Color");
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        NBTTagCompound t = pkt.getNbtCompound();
        if (!t.hasKey("Text")) this.text = null;
        this.readFromNBT(t);
    }
}
