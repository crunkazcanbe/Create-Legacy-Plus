package nl.melonstudios.create.tileentity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockSteamWhistle;
import nl.melonstudios.create.init.BlockInit;

import java.util.List;

/** Blows while powered on a heated, water-filled tank; client side plays the looping sound + steam puffs. */
public class TileEntitySteamWhistle extends TileEntity implements ITickable {
    public BlockSteamWhistle.Size size = BlockSteamWhistle.Size.MEDIUM;
    public float wiggle, prevWiggle;

    public int extensions() {
        int n = 0;
        for (BlockPos p = this.pos.up(); n < BlockSteamWhistle.MAX_EXTENSIONS && this.world.getBlockState(p).getBlock() == BlockInit.STEAM_WHISTLE_EXTENSION; p = p.up()) n++;
        return n;
    }

    public float pitch() { return (float) Math.pow(2, -2 * this.extensions() / 12.0); }

    /** needs redstone + a Fluid Tank with water whose column has heat underneath (state-based so the client agrees) */
    public boolean blowing() {
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof BlockSteamWhistle) || !s.getValue(BlockSteamWhistle.POWERED)) return false;
        TileEntity t = this.world.getTileEntity(this.pos.offset(BlockSteamWhistle.attached(s)));
        if (!(t instanceof TileEntityFluidTank)) return false;
        List<TileEntityFluidTank> col = ((TileEntityFluidTank) t).columnTanks();
        boolean water = false;
        for (TileEntityFluidTank c : col) water |= c.tank.getFluid() != null && c.tank.getFluid().getFluid() == FluidRegistry.WATER;
        return water && hot(this.world.getBlockState(col.get(0).getPos().down()));
    }

    private static boolean hot(IBlockState s) {
        Block b = s.getBlock();
        if (b instanceof BlockBlazeBurner) return s.getValue(BlockBlazeBurner.VARIANT).ordinal() >= 2;
        return b == Blocks.FIRE || b == Blocks.LAVA || b == Blocks.FLOWING_LAVA || b == Blocks.MAGMA;
    }

    @Override
    public void update() {
        if (!this.world.isRemote) return;
        this.clientTick();
    }

    @SideOnly(Side.CLIENT)
    private Object sound;

    @SideOnly(Side.CLIENT)
    private void clientTick() {
        this.prevWiggle = this.wiggle;
        boolean on = this.blowing();
        this.wiggle += ((on ? 1 : 0) - this.wiggle) * 0.4F;
        if (!on) return;
        nl.melonstudios.create.sound.WhistleSound ws = (nl.melonstudios.create.sound.WhistleSound) this.sound;
        if (ws == null || ws.isDonePlaying()) {
            this.sound = ws = new nl.melonstudios.create.sound.WhistleSound(this);
            net.minecraft.client.Minecraft.getMinecraft().getSoundHandler().playSound(ws);
        }
        if (this.world.getTotalWorldTime() % 4 == 0) {
            EnumFacing f = this.world.getBlockState(this.pos).getValue(BlockHorizontal.FACING).getOpposite();
            double y = this.pos.getY() + 0.9 + this.extensions();
            this.world.spawnParticle(EnumParticleTypes.CLOUD, this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.4, y, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.4,
                    f.getFrontOffsetX() * 0.08, 0.06, f.getFrontOffsetZ() * 0.08);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setByte("Size", (byte) this.size.ordinal()); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.size = BlockSteamWhistle.Size.values()[Math.max(0, Math.min(2, nbt.getByte("Size")))];
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        this.readFromNBT(pkt.getNbtCompound());
        this.world.markBlockRangeForRenderUpdate(this.pos, this.pos.up(BlockSteamWhistle.MAX_EXTENSIONS));
    }

    @Override
    public boolean shouldRefresh(net.minecraft.world.World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
