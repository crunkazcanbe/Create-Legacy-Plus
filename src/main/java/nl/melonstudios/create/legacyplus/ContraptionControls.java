package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionPulley;
import nl.melonstudios.create.kinetics.contraption.ActorContext;
import nl.melonstudios.create.kinetics.contraption.Contraption;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Create's Contraption Controls (ContraptionControlsBlock / -BlockEntity / -Movement, MIT).
 * <ul>
 * <li>Put an actor's item on it (right-click; empty = every actor). Right-click it on a moving contraption, or in the
 * world before assembling, to switch those drills/saws/ploughs/harvesters/deployers/rollers... on that contraption off
 * and on again.</li>
 * <li>In an elevator cabin it is the floor panel: scroll on it to pick a floor, right-click to send the cabin.</li>
 * </ul>
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ContraptionControls extends Block implements ITileEntityProvider {
    public ContraptionControls() {
        super(Material.IRON, MapColor.STONE);
        this.setSoundType(SoundType.METAL);
        this.setHardness(1.5F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockHorizontal.FACING); }

    @Override public int getMetaFromState(IBlockState s) { return s.getValue(BlockHorizontal.FACING).getHorizontalIndex(); }
    @Override public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.getHorizontal(meta)); }

    @Override
    public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(BlockHorizontal.FACING, r.rotate(s.getValue(BlockHorizontal.FACING))); }
    @Override public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(BlockHorizontal.FACING))); }

    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0, 0, 0, 1, 10 / 16.0, 1);
    @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return SHAPE; }
    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TE)) return false;
        if (world.isRemote) return true;
        TE c = (TE) te;
        ItemStack held = player.getHeldItemMainhand();
        if (!held.isEmpty() && !(held.getItem() instanceof nl.melonstudios.create.item.ItemWrench)) {
            c.filter = held.copy();
            c.filter.setCount(1);
            player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Controls: " + c.filter.getDisplayName()), true);
        } else if (player.isSneaking() && held.isEmpty()) {
            c.filter = ItemStack.EMPTY;
            player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Controls: all actors"), true);
        } else {
            c.disabled = !c.disabled;
            c.press = 4;
            world.playSound(null, pos, SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.4F, c.disabled ? 0.8F : 1.2F);
            player.sendStatusMessage(new TextComponentString((c.disabled ? TextFormatting.RED + "Disabled: " : TextFormatting.GREEN + "Enabled: ") + c.what()), true);
        }
        c.sync();
        return true;
    }

    public static class TE extends LPTileBase {
        public ItemStack filter = ItemStack.EMPTY;
        public boolean disabled;
        public int press;

        String what() { return this.filter.isEmpty() ? "all actors" : this.filter.getDisplayName(); }

        @Override protected void save(NBTTagCompound t) {
            if (!this.filter.isEmpty()) t.setTag("Filter", this.filter.writeToNBT(new NBTTagCompound()));
            t.setBoolean("Disabled", this.disabled);
        }

        @Override protected void load(NBTTagCompound t) {
            this.filter = t.hasKey("Filter") ? new ItemStack(t.getCompoundTag("Filter")) : ItemStack.EMPTY;
            this.disabled = t.getBoolean("Disabled");
        }
    }

    /** Create's Contraption.isActorTypeDisabled, read from the controls riding on the contraption */
    public static boolean isActorDisabled(Contraption c, ActorContext ctx) {
        if (c.tileEntities.isEmpty()) return false;
        ItemStack actor = null;
        for (TileEntity te : c.tileEntities.values()) {
            if (!(te instanceof TE) || !((TE) te).disabled) continue;
            ItemStack f = ((TE) te).filter;
            if (f.isEmpty()) return true;
            if (actor == null) {
                IBlockState s = c.getBlockState(ctx.pos);
                actor = new ItemStack(s.getBlock(), 1, s.getBlock().damageDropped(s));
            }
            if (f.getItem() == actor.getItem() && (!f.getHasSubtypes() || f.getMetadata() == actor.getMetadata())) return true;
        }
        return false;
    }

    /** action 0 = toggle actors, 1 = elevator: go to floor Y = arg */
    static void onContraptionClick(EntityPlayer player, EntityContraptionBase e, BlockPos local, int action, int arg) {
        Contraption c = e.attachedContraption();
        if (c == null) return;
        TileEntity te = c.getTileEntity(local);
        if (!(te instanceof TE)) return;
        if (action == 1 && e instanceof EntityContraptionPulley) {
            TileEntity p = e.world.getTileEntity(((EntityContraptionPulley) e).pulleyPos);
            if (!(p instanceof Elevator.PulleyTE)) return;
            BlockPos contact = new BlockPos(((Elevator.PulleyTE) p).columnX(), arg, ((Elevator.PulleyTE) p).columnZ());
            if (((Elevator.PulleyTE) p).floors().contains(contact)) Elevator.ContactBlock.callHere(e.world, contact);
            return;
        }
        TE controls = (TE) te;
        controls.disabled = !controls.disabled;
        e.world.playSound(null, e.posX, e.posY, e.posZ, SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.4F, controls.disabled ? 0.8F : 1.2F);
        player.sendStatusMessage(new TextComponentString((controls.disabled ? TextFormatting.RED + "Disabled: " : TextFormatting.GREEN + "Enabled: ") + controls.what()), true);
    }
}
