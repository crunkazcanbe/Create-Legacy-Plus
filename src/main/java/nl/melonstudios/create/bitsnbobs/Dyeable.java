package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import nl.melonstudios.create.block.BlockFluidPipe;
import nl.melonstudios.create.block.BlockFluidTank;
import nl.melonstudios.create.init.BlockInit;

import javax.annotation.Nullable;

/**
 * Dyeable fluid pipes and fluid tanks: use a dye on a pipe or a tank (the whole tank stack) to colour it; a water
 * bucket washes the colour off. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): DyeablePipeBehaviour,
 * DyeableTankBehaviour and BaseDyeableBehaviour (there the colour sits on the block entity; 1.12 pipes have none, so
 * here each colour is its own block, retextured).
 */
public final class Dyeable {
    private Dyeable() { }

    public static class Pipe extends BlockFluidPipe {
        public final EnumDyeColor color;

        public Pipe(EnumDyeColor color) { this.color = color; }
    }

    public static class Tank extends BlockFluidTank {
        public final EnumDyeColor color;

        public Tank(EnumDyeColor color) { this.color = color; }
    }

    @Nullable
    static Block pipeFor(@Nullable EnumDyeColor c) { return c == null ? BlockInit.FLUID_PIPE : BnbInit.DYED_PIPES[c.getMetadata()]; }

    @Nullable
    static Block tankFor(@Nullable EnumDyeColor c) { return c == null ? BlockInit.FLUID_TANK : BnbInit.DYED_TANKS[c.getMetadata()]; }

    /** colour (or wash: dye == null) the pipe / tank at pos; true when something changed */
    static boolean apply(World w, BlockPos pos, @Nullable EnumDyeColor dye, EntityPlayer p) {
        IBlockState s = w.getBlockState(pos);
        Block b = s.getBlock();
        if (BnbConfig.dyeablePipes && (b == BlockInit.FLUID_PIPE || b instanceof Pipe)) {
            Block to = pipeFor(dye);
            if (to == b) return false;
            if (!w.isRemote) {
                w.setBlockState(pos, to.getStateFromMeta(b.getMetaFromState(s)), 3);
                effects(w, pos, dye);
            }
            return true;
        }
        if (BnbConfig.dyeableTanks && (b == BlockInit.FLUID_TANK || b instanceof Tank)) {
            Block to = tankFor(dye);
            if (to == b) return false;
            if (!w.isRemote) {
                BlockPos bottom = pos;
                while (w.getBlockState(bottom.down()).getBlock() == b) bottom = bottom.down();
                // the whole stack keeps its fluid: copy every tank's data over
                for (BlockPos q = bottom; w.getBlockState(q).getBlock() == b; q = q.up()) {
                    TileEntity t = w.getTileEntity(q);
                    NBTTagCompound keep = t == null ? null : t.writeToNBT(new NBTTagCompound());
                    w.setBlockState(q, to.getDefaultState(), 2);
                    TileEntity n = w.getTileEntity(q);
                    if (keep != null && n != null) { n.readFromNBT(keep); n.markDirty(); }
                    effects(w, q, dye);
                }
                for (BlockPos q = bottom; w.getBlockState(q).getBlock() == to; q = q.up()) {
                    IBlockState ns = w.getBlockState(q);
                    w.notifyBlockUpdate(q, ns, ns, 3);
                }
            }
            return true;
        }
        return false;
    }

    private static void effects(World w, BlockPos pos, @Nullable EnumDyeColor dye) {
        if (!(w instanceof WorldServer)) return;
        ((WorldServer) w).spawnParticle(dye == null ? EnumParticleTypes.WATER_SPLASH : EnumParticleTypes.SPELL_MOB, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                8, 0.3, 0.3, 0.3, 0, new int[0]);
    }

    static boolean isWash(ItemStack s) { return s.getItem() == net.minecraft.init.Items.WATER_BUCKET; }
}
