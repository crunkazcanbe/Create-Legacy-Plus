package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockDrill;
import nl.melonstudios.create.kinetics.contraption.ContraptionInventory;
import nl.melonstudios.create.kinetics.contraption.accessor.IContraptionAccessor;
import nl.melonstudios.create.tileentity.actor.TileEntityDrill;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Create's Mechanical Roller (RollerBlock / RollerBlockEntity / RollerMovementBehaviour, MIT). On a moving contraption
 * it flattens what is in front of it (like a drill) and paves the ground under it with the block in its filter, taken
 * from the contraption's storage. Modes (scroll with a wrench): Tunnel Pave (replace the surface), Straight Fill
 * (also fill the gap straight down, up to 16 deep) and Wide Fill (fill down widening like a slope). Right-click with a
 * block to set the paving material, empty sneak-right-click to clear (then it only flattens).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockRoller extends BlockDrill {
    public static final String[] MODES = {"Tunnel Pave", "Straight Fill", "Wide Fill"};

    public BlockRoller() { super(MapColor.STONE, SoundType.METAL); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return false; }

    @Override
    public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return FULL_BLOCK_AABB; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return false;
        ItemStack held = player.getHeldItemMainhand();
        if (held.getItem() instanceof nl.melonstudios.create.item.ItemWrench) return false;
        if (!(held.getItem() instanceof ItemBlock) && !(held.isEmpty() && player.isSneaking())) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TE)) return false;
        if (world.isRemote) return true;
        ((TE) te).filter = held.isEmpty() ? ItemStack.EMPTY : new ItemStack(held.getItem(), 1, held.getMetadata());
        te.markDirty();
        player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Paving: " + (held.isEmpty() ? "none (flatten only)" : held.getDisplayName())), true);
        return true;
    }

    public static class TE extends TileEntityDrill implements ITileEntityWithSubInteractions {
        public ItemStack filter = ItemStack.EMPTY;
        public int mode;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public TE() {
            SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
                if (!(held.getItem() instanceof nl.melonstudios.create.item.ItemWrench)) return false;
                this.mode = Math.floorMod(this.mode + Integer.signum(direction), MODES.length);
                if (player != null && !this.world.isRemote) player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Roller mode: " + MODES[this.mode]), true);
                this.markDirty();
                return true;
            };
            this.boxes.add(SubInteractionBox.Helper.createCenteredSide(EnumFacing.UP, 0.5F, scroll));
        }

        @Override
        public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        @Override
        public void contraptionTick(IContraptionAccessor contraption, World world, Vector3fc position, BlockPos blockPosition, boolean moved, Vector3fc movement) {
            super.contraptionTick(contraption, world, position, blockPosition, moved, movement);
            if (!moved || world.isRemote || this.filter.isEmpty() || !(this.filter.getItem() instanceof ItemBlock)) return;
            Block block = ((ItemBlock) this.filter.getItem()).getBlock();
            @SuppressWarnings("deprecation")
            IBlockState paving = block.getStateFromMeta(this.filter.getItem().getMetadata(this.filter.getMetadata()));
            BlockPos below = blockPosition.down();
            this.pave(contraption, world, below, paving);
            if (this.mode == 0) return;
            // fill the gap below, straight (1 wide) or widening by one on each side per block down (Create's wide fill)
            Vector3f side = new Vector3f();
            EnumFacing local = this.getState().getValue(FACING);
            contraption.getNormal(local.rotateY(), side);
            EnumFacing across = EnumFacing.getFacingFromVector(side.x, 0, side.z);
            for (int d = 1; d <= 16; d++) {
                BlockPos p = below.down(d);
                if (!replaceable(world, p)) break;
                int w = this.mode == 2 ? d : 0;
                for (int o = -w; o <= w; o++) {
                    BlockPos q = p.offset(across, o);
                    if (o == 0 || replaceable(world, q)) this.place(contraption, world, q, paving);
                }
            }
        }

        private static boolean replaceable(World w, BlockPos p) {
            IBlockState s = w.getBlockState(p);
            return s.getBlock().isAir(s, w, p) || s.getBlock().isReplaceable(w, p) || s.getMaterial().isLiquid();
        }

        /** Create's TUNNEL_PAVE: swap the surface block for the paving block (its drops go to storage) */
        private void pave(IContraptionAccessor c, World world, BlockPos p, IBlockState paving) {
            IBlockState s = world.getBlockState(p);
            if (s == paving) return;
            float hardness = s.getBlockHardness(world, p);
            if (hardness < 0 || hardness > 50) return;
            if (!replaceable(world, p)) {
                if (c.getInventory().retrieveItem(this.filter.getItem(), this.filter.getMetadata(), 1, true).isEmpty()) return;
                NonNullList<ItemStack> drops = NonNullList.create();
                s.getBlock().getDrops(drops, world, p, s, 0);
                ContraptionInventory inv = c.getInventory();
                for (ItemStack d : drops) {
                    ItemStack left = inv.insertItem(d, false);
                    if (!left.isEmpty()) Block.spawnAsEntity(world, p, left);
                }
                world.setBlockToAir(p);
            }
            this.place(c, world, p, paving);
        }

        private void place(IContraptionAccessor c, World world, BlockPos p, IBlockState paving) {
            if (!replaceable(world, p)) return;
            if (c.getInventory().retrieveItem(this.filter.getItem(), this.filter.getMetadata(), 1, false).isEmpty()) return;
            world.setBlockState(p, paving, 3);
            world.playSound(null, p, paving.getBlock().getSoundType(paving, world, p, null).getPlaceSound(), net.minecraft.util.SoundCategory.BLOCKS, 0.5F, 1.0F);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            if (!this.filter.isEmpty()) nbt.setTag("Filter", this.filter.writeToNBT(new NBTTagCompound()));
            nbt.setByte("Mode", (byte) this.mode);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.filter = nbt.hasKey("Filter") ? new ItemStack(nbt.getCompoundTag("Filter")) : ItemStack.EMPTY;
            this.mode = nbt.getByte("Mode");
        }
    }
}
